package io.orama.marketdata.securitymaster.refresh.snapshot;

import io.orama.marketdata.common.task.TaskLeaseStore;
import io.orama.marketdata.common.task.TaskTable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static io.orama.marketdata.common.validation.DomainChecks.positive;

@Repository
public class CorporateSnapshotTaskRepository {

    private static final int QUERY_TIMEOUT_SECONDS = 10;

    private final JdbcClient jdbc;
    private final TaskLeaseStore leaseStore;

    public CorporateSnapshotTaskRepository(DataSource dataSource, TaskLeaseStore leaseStore) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
        this.jdbc = JdbcClient.create(jdbcTemplate);
        this.leaseStore = leaseStore;
    }

    // Only a fixed SQL clause is interpolated; all values use bound parameters.
    @SuppressWarnings("java:S2077")
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = QUERY_TIMEOUT_SECONDS)
    public Optional<CorporateSnapshotClaim> claimNext(
        Duration leaseDuration,
        Collection<Long> excludedTaskIds
    ) {
        long leaseMillis = positive(leaseDuration, "leaseDuration").toMillis();
        var excludedIds = List.copyOf(excludedTaskIds);

        String exclusion = excludedIds.isEmpty()
            ? ""
            : "and task.id not in (:excludedIds)";

        var statement = jdbc.sql("""
                with candidate as (
                    select task.id,
                           ul.isin,
                           ul.currency as currency_code,
                           case when ul.identity_changed_at is not null or exists (
                               select 1 from listing historical
                               join instrument i on i.id = historical.instrument_id
                               where historical.exchange_id = ul.exchange_id
                                 and historical.ticker = ul.ticker
                                 and i.isin <> ul.isin
                           ) then coalesce(ul.identity_changed_at, ul.created_at) end as quote_not_before
                    from corporate_snapshot_task task
                    join universe_listing ul
                        on ul.exchange_id = task.exchange_id
                        and ul.ticker = task.ticker
                    where task.next_run_at <= statement_timestamp()
                        and (task.lease_until is null or task.lease_until <= statement_timestamp())
                        %s
                    order by task.next_run_at, task.last_attempted_at nulls first, task.id
                    limit 1
                    for update of task skip locked
                )
                update corporate_snapshot_task task
                set
                    last_attempted_at = statement_timestamp(),
                    lease_until = statement_timestamp() + (:leaseMillis * interval '1 millisecond'),
                    claim_version = task.claim_version + 1
                from candidate
                where task.id = candidate.id
                returning
                    task.id as task_id,
                    task.ticker,
                    candidate.isin,
                    task.exchange_id,
                    candidate.currency_code,
                    candidate.quote_not_before,
                    task.claim_version
                """.formatted(exclusion))
            .param("leaseMillis", leaseMillis);

        if (!excludedIds.isEmpty())
            statement = statement.param("excludedIds", excludedIds);

        return statement.query((rs, _) -> {
            var quoteNotBefore = rs.getObject("quote_not_before", OffsetDateTime.class);
            return new CorporateSnapshotClaim(
                rs.getLong("task_id"),
                rs.getString("ticker"),
                rs.getString("isin"),
                rs.getLong("exchange_id"),
                rs.getString("currency_code"),
                quoteNotBefore == null ? null : quoteNotBefore.toInstant(),
                rs.getLong("claim_version")
            );
        }).optional();
    }

    @Transactional(
        propagation = Propagation.REQUIRES_NEW,
        timeout = QUERY_TIMEOUT_SECONDS
    )
    public boolean renew(
        CorporateSnapshotClaim claim,
        Duration duration) {
        return leaseStore.renew(
            TaskTable.CORPORATE_SNAPSHOT,
            claim.taskId(),
            claim.claimVersion(),
            duration
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockAndVerify(CorporateSnapshotClaim claim) {
        boolean owned = leaseStore.lockAndCheckOwnership(
            TaskTable.CORPORATE_SNAPSHOT,
            claim.taskId(),
            claim.claimVersion()
        );

        if (!owned) throw new StaleCorporateSnapshotClaimException(claim);

        boolean matchesListing = jdbc.sql("""
                    select exists(
                        select 1
                        from corporate_snapshot_task
                        where id = :taskId
                            and exchange_id = :exchangeId
                            and ticker = :ticker
                    )
                """)
            .param("taskId", claim.taskId())
            .param("exchangeId", claim.exchangeId())
            .param("ticker", claim.ticker())
            .query(Boolean.class)
            .single();

        if (!matchesListing) throw new StaleCorporateSnapshotClaimException(claim);

        ensureInputsCurrent(claim);
    }

    private void ensureInputsCurrent(CorporateSnapshotClaim claim) {
        boolean valid = jdbc.sql("""
                select exists (
                    select 1
                    from corporate_snapshot_task task
                    join universe_listing ul
                        on ul.exchange_id = task.exchange_id
                        and ul.ticker = task.ticker
                    where task.id = :taskId
                        and ul.isin = :isin
                        and ul.currency = :currencyCode
                )
                """)
            .param("taskId", claim.taskId())
            .param("isin", claim.isin())
            .param("currencyCode", claim.currencyCode())
            .query(Boolean.class)
            .single();

        if (!valid)
            throw new IllegalStateException(
                "Snapshot input changed, disappeared or conflicting an existing listing: task=%d, expectedIsin=%s, expectedCurrency=%s"
                    .formatted(claim.taskId(), claim.isin(), claim.currencyCode())
            );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(CorporateSnapshotClaim claim, Duration refreshInterval) {
        int updated = jdbc.sql("""
                update corporate_snapshot_task
                set last_success_at = statement_timestamp(),
                    next_run_at = statement_timestamp() + (:refreshMs * interval '1 millisecond'),
                    lease_until = null
                where id = :taskId
                    and claim_version = :claimVersion
                    and lease_until is not null
                """)
            .param("taskId", claim.taskId())
            .param("claimVersion", claim.claimVersion())
            .param("refreshMs", positive(refreshInterval, "refreshInterval").toMillis())
            .update();

        if (updated != 1)
            throw new StaleCorporateSnapshotClaimException(claim);
    }

    @Transactional(
        propagation = Propagation.REQUIRES_NEW,
        timeout = QUERY_TIMEOUT_SECONDS
    )
    public boolean release(CorporateSnapshotClaim claim) {
        return leaseStore.release(
            TaskTable.CORPORATE_SNAPSHOT,
            claim.taskId(),
            claim.claimVersion()
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = QUERY_TIMEOUT_SECONDS)
    public boolean scheduleRetry(CorporateSnapshotClaim claim, Duration delay) {
        return leaseStore.scheduleRetry(TaskTable.CORPORATE_SNAPSHOT, claim.taskId(), claim.claimVersion(), delay);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void invalidateAndEnsureTasks(Collection<CorporateSnapshotTaskKey> keys) {
        if (keys.isEmpty()) return;

        List<Object[]> taskKeys = keys.stream()
            .distinct()
            .map(key -> new Object[]{key.exchangeId(), key.ticker()})
            .toList();

        jdbc.sql("""
                insert into corporate_snapshot_task(exchange_id, ticker)
                select requested.exchange_id, requested.ticker
                from (values :taskKeys) as requested(exchange_id, ticker)
                order by requested.exchange_id, requested.ticker
                on conflict (exchange_id, ticker)
                do update set claim_version = corporate_snapshot_task.claim_version + 1,
                              next_run_at = statement_timestamp(),
                              lease_until = null
                """)
            .param("taskKeys", taskKeys)
            .update();
    }

}
