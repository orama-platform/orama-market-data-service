package io.orama.marketdata.universe;

import io.orama.marketdata.common.task.TaskLeaseStore;
import io.orama.marketdata.common.task.TaskTable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.Optional;

import static io.orama.marketdata.common.validation.DomainChecks.positive;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static org.springframework.transaction.annotation.Propagation.REQUIRES_NEW;

@Repository("universeClaimRepository")
public class MarketClaimRepository {

    private static final int QUERY_TIMEOUT_SECONDS = 10;

    private final JdbcClient jdbc;
    private final TaskLeaseStore leaseStore;

    public MarketClaimRepository(DataSource dataSource, TaskLeaseStore leaseStore) {
        JdbcTemplate template = new JdbcTemplate(dataSource);
        template.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
        jdbc = JdbcClient.create(template);
        this.leaseStore = leaseStore;
    }

    @Transactional(propagation = MANDATORY)
    public void lockAndVerify(MarketClaim claim) {

        boolean owned = leaseStore.lockAndCheckOwnership(
            TaskTable.UNIVERSE_DISCOVERY,
            claim.taskId(),
            claim.claimVersion()
        );

        if (!owned) throw new StaleMarketClaimException(claim);

        boolean matchesMarket = jdbc.sql("""
            select  exists (
                select 1
                from universe_discovery_task
                where id = :taskId
                    and provider_market_id = :marketId
            )
            """)
            .param("taskId", claim.taskId())
            .param("marketId", claim.marketId())
            .query(Boolean.class)
            .single();

        if (!matchesMarket) throw new StaleMarketClaimException(claim);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 10)
    public Optional<MarketClaim> claimNext(String provider, Duration leaseDuration) {
        long leaseMillis = positive(leaseDuration, "leaseDuration").toMillis();

        return jdbc.sql("""
                with candidate as (
                    select
                        task.id,
                        pm.code as market_code
                    from universe_discovery_task task
                    join provider_market pm
                        on pm.id = task.provider_market_id
                    join provider p on p.id = pm.provider_id
                    where p.code = :provider
                        and task.next_run_at <= statement_timestamp()
                        and (
                            task.lease_until is null
                            or task.lease_until <= statement_timestamp()
                        )
                    order by
                        task.next_run_at,
                        task.last_attempted_at asc nulls first,
                        task.id
                    limit 1
                    for update of task skip locked
                )
                update universe_discovery_task task
                set lease_until = statement_timestamp() + (:millis * interval '1 millisecond'),
                    claim_version = task.claim_version + 1,
                    last_attempted_at = statement_timestamp()
                from candidate
                where task.id = candidate.id
                returning 
                    task.id as task_id,
                    task.provider_market_id as market_id,
                    candidate.market_code,
                    task.claim_version
                """)
            .param("provider", provider)
            .param("millis", leaseMillis)
            .query((rs, row) -> new MarketClaim(
                rs.getLong("task_id"),
                rs.getLong("market_id"),
                rs.getString("market_code"),
                rs.getLong("claim_version")
            ))
            .optional();
    }

    @Transactional(propagation = MANDATORY)
    public void complete(MarketClaim claim, Duration refreshInterval) {
        int updated = jdbc.sql("""
                update universe_discovery_task
                set last_success_at = statement_timestamp(),
                    next_run_at = statement_timestamp() + (:millis * interval '1 millisecond'),
                    lease_until = null
                where id = :id
                    and claim_version = :version
                    and lease_until is not null
                """)
            .param("id", claim.taskId())
            .param("version", claim.claimVersion())
            .param("millis", refreshInterval.toMillis())
            .update();

        if (updated != 1)
            throw new StaleMarketClaimException(claim);
    }


    @Transactional(propagation = REQUIRES_NEW, timeout = 10)
    public boolean renew(MarketClaim claim, Duration duration) {
        return leaseStore.renew(
            TaskTable.UNIVERSE_DISCOVERY,
            claim.taskId(),
            claim.claimVersion(),
            duration
        );
    }

    @Transactional(propagation = REQUIRES_NEW, timeout = 10)
    public boolean scheduleRetry(MarketClaim claim, Duration duration) {
        return leaseStore.scheduleRetry(TaskTable.UNIVERSE_DISCOVERY, claim.taskId(), claim.claimVersion(), duration);
    }

}
