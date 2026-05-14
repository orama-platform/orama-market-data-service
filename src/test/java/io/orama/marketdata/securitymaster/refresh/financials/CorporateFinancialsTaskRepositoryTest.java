package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.common.task.TaskLeaseStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;

@JdbcTest(properties = {
    "spring.datasource.url=jdbc:tc:postgresql:18.3:///financials_claims",
    "spring.datasource.username=",
    "spring.datasource.password=",
    "spring.datasource.hikari.maximum-pool-size=2"
})
@AutoConfigureTestDatabase(replace = NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@Import({CorporateFinancialsTaskRepository.class, TaskLeaseStore.class})
@Transactional(propagation = NOT_SUPPORTED)
@DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)
class CorporateFinancialsTaskRepositoryTest {

    @Test
    void competingClaimSkipsLockedTaskAndLeavesItAvailableAfterUnlock(
        @Autowired CorporateFinancialsTaskRepository tasks,
        @Autowired JdbcClient jdbc,
        @Autowired PlatformTransactionManager transactionManager
    ) {
        var taskIds = jdbc.sql("""
            with issuers as (
                insert into corporate (name, cik) values
                    ('First Issuer', '0000000002'),
                    ('Second Issuer', '0000000003')
                returning id
            ), queued_tasks as (
                insert into corporate_financials_task (corporate_id) select id from issuers
                returning id
            )
            select id from queued_tasks order by id
            """).query(Long.class).list();
        assertThat(taskIds).hasSize(2);
        var firstTaskId = taskIds.getFirst();
        var secondTaskId = taskIds.getLast();
        var leaseDuration = Duration.ofMinutes(5);

        var holdingTransaction = new TransactionTemplate(transactionManager);
        holdingTransaction.setTimeout(15);
        holdingTransaction.executeWithoutResult(_ -> {
            lockTask(jdbc, firstTaskId);

            // claimNext starts a separate transaction while the first task stays locked.
            var claim = tasks.claimNext(leaseDuration, Set.of()).orElseThrow();
            assertThat(claim.taskId()).isEqualTo(secondTaskId);
        });

        var claimAfterUnlock = tasks.claimNext(leaseDuration, Set.of()).orElseThrow();
        assertThat(claimAfterUnlock.taskId()).isEqualTo(firstTaskId);
    }

    @Test
    void expiredClaimCannotPassWriteOwnershipCheckBeforeReassignment(
        @Autowired CorporateFinancialsTaskRepository tasks,
        @Autowired JdbcClient jdbc,
        @Autowired PlatformTransactionManager transactionManager
    ) {
        enqueueFinancialsTask(jdbc);
        var claim = tasks.claimNext(Duration.ofMinutes(5), Set.of()).orElseThrow();
        var transactions = new TransactionTemplate(transactionManager);
        transactions.setTimeout(15);

        transactions.executeWithoutResult(_ -> tasks.lockAndVerify(claim));
        expireLease(jdbc, claim.taskId());

        assertThatExceptionOfType(StaleCorporateFinancialsClaimException.class)
            .isThrownBy(() -> transactions.executeWithoutResult(_ -> tasks.lockAndVerify(claim)));
    }

    @Test
    void writeOwnershipCheckRejectsLeaseThatExpiresWhileWaitingForRowLock(
        @Autowired CorporateFinancialsTaskRepository tasks,
        @Autowired JdbcClient jdbc,
        @Autowired PlatformTransactionManager transactionManager
    ) {
        enqueueFinancialsTask(jdbc);
        var claim = tasks.claimNext(Duration.ofMinutes(5), Set.of()).orElseThrow();
        var holdingTransaction = new TransactionTemplate(transactionManager);
        holdingTransaction.setTimeout(15);
        var writeTransaction = new TransactionTemplate(transactionManager);
        writeTransaction.setTimeout(15);

        try (var worker = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory())) {
            var write = holdingTransaction.execute(_ -> {
                lockTask(jdbc, claim.taskId());
                int holderPid = backendPid(jdbc);
                var writerPid = new CompletableFuture<Integer>();
                var pending = worker.submit(() -> writeTransaction.executeWithoutResult(_ -> {
                    writerPid.complete(backendPid(jdbc));
                    tasks.lockAndVerify(claim);
                }));

                await("PostgreSQL reports the financials write waiting for the task lock")
                    .pollInSameThread()
                    .atMost(Duration.ofSeconds(8))
                    .failFast("The financials write finished before the task lock was released", pending::isDone)
                    .until(() -> {
                        var pid = writerPid.getNow(null);
                        return pid != null && jdbc.sql("select :holderPid = any(pg_blocking_pids(:writerPid))")
                            .param("holderPid", holderPid).param("writerPid", pid)
                            .query(Boolean.class).single();
                    });

                // The new expiry is after the waiting transaction started, but before it acquires the row lock.
                int expired = jdbc.sql("""
                    update corporate_financials_task set lease_until = clock_timestamp()
                    where id = :id and lease_until > clock_timestamp()
                    """).param("id", claim.taskId()).update();
                assertThat(expired).isEqualTo(1);
                return pending;
            });

            assertThatThrownBy(() -> write.get(10, SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(StaleCorporateFinancialsClaimException.class);
        }
    }

    @Test
    void staleWorkerCannotReleaseItsSuccessorsLease(
        @Autowired CorporateFinancialsTaskRepository tasks,
        @Autowired JdbcClient jdbc
    ) {
        enqueueFinancialsTask(jdbc);
        var duration = Duration.ofMinutes(5);
        var first = tasks.claimNext(duration, Set.of()).orElseThrow();

        expireLease(jdbc, first.taskId());
        var successor = tasks.claimNext(duration, Set.of()).orElseThrow();
        assertThat(successor.taskId()).isEqualTo(first.taskId());
        assertThat(successor.claimVersion()).isGreaterThan(first.claimVersion());

        assertThat(tasks.scheduleRetry(first, Duration.ofHours(1))).isFalse();
        assertThat(tasks.release(first)).isFalse();
        assertThat(tasks.renew(successor, duration)).isTrue();
    }

    private static void enqueueFinancialsTask(JdbcClient jdbc) {
        jdbc.sql("""
            with issuer as (
                insert into corporate (name, cik) values ('Test Issuer', '0000000001')
                returning id
            )
            insert into corporate_financials_task (corporate_id) select id from issuer
            """).update();
    }

    private static void lockTask(JdbcClient jdbc, long taskId) {
        jdbc.sql("select id from corporate_financials_task where id = :id for update")
            .param("id", taskId).query(Long.class).single();
    }

    private static int backendPid(JdbcClient jdbc) {
        return jdbc.sql("select pg_backend_pid()").query(Integer.class).single();
    }

    private static void expireLease(JdbcClient jdbc, long taskId) {
        int updated = jdbc.sql("""
            update corporate_financials_task set lease_until = clock_timestamp() - interval '1 second'
            where id = :id
            """).param("id", taskId).update();
        assertThat(updated).isEqualTo(1);
    }
}
