package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.common.task.TaskLeaseStore;
import io.orama.marketdata.common.task.TaskTable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static io.orama.marketdata.common.validation.DomainChecks.positive;

@Repository
public class CorporateFinancialsTaskRepository {

    private static final int QUERY_TIMEOUT_SECONDS = 10;

    private final JdbcClient jdbc;
    private final TaskLeaseStore leaseStore;

    public CorporateFinancialsTaskRepository(DataSource dataSource, TaskLeaseStore leaseStore) {
        JdbcTemplate template = new JdbcTemplate(dataSource);
        template.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
        this.jdbc = JdbcClient.create(template);
        this.leaseStore = leaseStore;
    }


    @SuppressWarnings("java:S2077")
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = QUERY_TIMEOUT_SECONDS)
    public Optional<CorporateFinancialsClaim> claimNext(Duration duration, Set<Long> claimedTaskIds) {
        long leaseMs = positive(duration, "duration").toMillis();
        var excludedIds = List.copyOf(claimedTaskIds);

        String exclusion = excludedIds.isEmpty() ? "" : "and task.id not in (:excludedIds)";
        var statement = jdbc.sql("""
                with candidate as (
                    select task.id, task.corporate_id
                    from corporate_financials_task task
                    where task.next_run_at <= statement_timestamp()
                        and (task.lease_until is null or task.lease_until <= statement_timestamp())
                        %s
                    order by task.next_run_at, task.last_attempted_at nulls first, task.id
                    limit 1
                    for update of task skip locked
                )
                update corporate_financials_task task
                set
                    last_attempted_at = statement_timestamp(),
                    lease_until = statement_timestamp() + (:leaseMs * interval '1 millisecond'),
                    claim_version = task.claim_version + 1
                from candidate
                where task.id = candidate.id
                returning
                    task.id as task_id,
                    task.corporate_id,
                    task.claim_version
                """.formatted(exclusion))
            .param("leaseMs", leaseMs);

        if (!excludedIds.isEmpty())
            statement = statement.param("excludedIds", excludedIds);

        return statement.query((rs, _) -> new CorporateFinancialsClaim(
                rs.getLong("task_id"),
                rs.getLong("corporate_id"),
                rs.getLong("claim_version")
            ))
            .optional();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = QUERY_TIMEOUT_SECONDS)
    public boolean release(CorporateFinancialsClaim claim) {
        return leaseStore.release(
            TaskTable.CORPORATE_FINANCIALS,
            claim.taskId(),
            claim.claimVersion()
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = QUERY_TIMEOUT_SECONDS)
    public boolean scheduleRetry(CorporateFinancialsClaim claim, Duration delay) {
        return leaseStore.scheduleRetry(TaskTable.CORPORATE_FINANCIALS, claim.taskId(), claim.claimVersion(), delay);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockAndVerify(CorporateFinancialsClaim claim) {
        boolean owned = leaseStore.lockAndCheckOwnership(
            TaskTable.CORPORATE_FINANCIALS,
            claim.taskId(),
            claim.claimVersion()
        );

        if (!owned)
            throw new StaleCorporateFinancialsClaimException(claim);

        boolean matchesCorporate = jdbc.sql("""
                select exists(
                    select 1
                    from corporate_financials_task
                    where id = :taskId
                        and corporate_id = :corporateId
                )
                """)
            .param("taskId", claim.taskId())
            .param("corporateId", claim.corporateId())
            .query(Boolean.class)
            .single();

        if (!matchesCorporate)
            throw new StaleCorporateFinancialsClaimException(claim);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(CorporateFinancialsClaim claim, Duration refreshInterval) {
        int updated = jdbc.sql("""
                update corporate_financials_task
                set last_success_at = statement_timestamp(),
                    next_run_at = statement_timestamp() + (:refreshMs * interval '1 millisecond'),
                    lease_until = null
                where id = :taskId
                    and corporate_id = :corporateId
                    and claim_version = :claimVersion
                    and lease_until is not null
                """)
            .param("taskId", claim.taskId())
            .param("corporateId", claim.corporateId())
            .param("claimVersion", claim.claimVersion())
            .param("refreshMs", positive(refreshInterval, "refreshInterval").toMillis())
            .update();

        if (updated != 1)
            throw new StaleCorporateFinancialsClaimException(claim);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = QUERY_TIMEOUT_SECONDS)
    public boolean renew(CorporateFinancialsClaim claim, Duration duration) {
        return leaseStore.renew(
            TaskTable.CORPORATE_FINANCIALS,
            claim.taskId(),
            claim.claimVersion(),
            duration
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureTaskExists(Long corporateId) {
        positive(corporateId, "corporateId");

        jdbc.sql("""
                insert into corporate_financials_task (corporate_id)
                select :corporateId
                where not exists (
                    select 1
                    from corporate_financials_task
                    where corporate_id = :corporateId
                )
                on conflict (corporate_id) do nothing 
                """)
            .param("corporateId", corporateId)
            .update();
    }

}
