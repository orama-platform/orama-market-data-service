package io.orama.marketdata.common.task;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.time.Duration;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.positive;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Repository
public class TaskLeaseStore {

    private static final int QUERY_TIMEOUT_SECONDS = 10;

    private final JdbcClient jdbc;

    public TaskLeaseStore(DataSource dataSource) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
        this.jdbc = JdbcClient.create(jdbcTemplate);
    }

    @SuppressWarnings("java:S2077")
    @Transactional(propagation = MANDATORY)
    public boolean renew(TaskTable table, Long taskId, long claimVersion, Duration duration) {
        nonNull(table, "table");
        positive(taskId, "taskId");
        positive(claimVersion, "claimVersion");

        long leaseMs = positive(duration, "duration").toMillis();

        if (!lockRow(table, taskId))
            return false;

        return jdbc.sql("""
                update %s
                set lease_until = clock_timestamp() + (:leaseMs * interval '1 millisecond')
                where id = :taskId
                    and claim_version = :claimVersion
                    and lease_until > clock_timestamp()
                """.formatted(table.sqlName()))
            .param("taskId", taskId)
            .param("claimVersion", claimVersion)
            .param("leaseMs", leaseMs)
            .update() == 1;
    }

    @SuppressWarnings("java:S2077")
    private boolean lockRow(TaskTable table, Long taskId) {
        return jdbc.sql("""
                select id
                from %s
                where id = :taskId
                for update
                """.formatted(table.sqlName()))
            .param("taskId", taskId)
            .query(Long.class)
            .optional()
            .isPresent();
    }

    @SuppressWarnings("java:S2077")
    @Transactional(propagation = MANDATORY)
    public boolean lockAndCheckOwnership(TaskTable table, Long taskId, Long claimVersion) {
        nonNull(table, "table");
        positive(taskId, "taskId");
        positive(claimVersion, "claimVersion");

        if (!lockRow(table, taskId))
            return false;

        return jdbc.sql("""
                    select exists(
                        select 1
                        from %s
                        where id = :taskId
                            and claim_version = :claimVersion
                            and lease_until > clock_timestamp()
                    )
                """.formatted(table.sqlName()))
            .param("taskId", taskId)
            .param("claimVersion", claimVersion)
            .query(Boolean.class)
            .single();
    }

    @SuppressWarnings("java:S2077")
    @Transactional(propagation = MANDATORY)
    public boolean release(TaskTable table, Long taskId, Long claimVersion) {
        nonNull(table, "table");
        positive(taskId, "taskId");
        positive(claimVersion, "claimVersion");

        return jdbc.sql("""
                update %s
                set lease_until = null
                where id = :taskId
                    and claim_version = :claimVersion
                    and lease_until is not null
                """.formatted(table.sqlName()))
            .param("taskId", taskId)
            .param("claimVersion", claimVersion)
            .update() == 1;
    }

    @SuppressWarnings("java:S2077")
    @Transactional(propagation = MANDATORY)
    public boolean scheduleRetry(TaskTable table, Long taskId, Long claimVersion, Duration delay) {
        nonNull(table, "table");
        positive(taskId, "taskId");
        positive(claimVersion, "claimVersion");
        long delayMs = positive(delay, "delay").toMillis();

        return jdbc.sql("""
                update %s
                set next_run_at = statement_timestamp() + (:delayMs * interval '1 millisecond'),
                    lease_until = null
                where id = :taskId
                    and claim_version = :claimVersion
                    and lease_until is not null
                """.formatted(table.sqlName()))
            .param("taskId", taskId)
            .param("claimVersion", claimVersion)
            .param("delayMs", delayMs)
            .update() == 1;
    }

}
