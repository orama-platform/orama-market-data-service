package io.orama.marketdata.provider;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Component("providerRequests")
public class ProviderRequestGuard {

    private static final Duration MIN_COOLDOWN = Duration.ofMinutes(15);
    private static final Duration MAX_RETRY_AFTER = Duration.ofDays(7);

    private final JdbcClient jdbc;
    private final Clock clock;

    public ProviderRequestGuard(DataSource dataSource, Clock clock) {
        var template = new JdbcTemplate(dataSource);
        template.setQueryTimeout(5);
        this.jdbc = JdbcClient.create(template);
        this.clock = clock;
    }

    public boolean isCoolingDown(String provider) {
        return !remainingCooldown(provider).isZero();
    }

    public <T> T fetch(String provider, Supplier<T> request) {
        var remaining = remainingCooldown(provider);
        if (!remaining.isZero())
            throw new CoolingDown(provider, remaining, null);

        try {
            return request.get();
        } catch (RuntimeException failure) {
            var http = findHttpFailure(failure);
            if (http == null)
                throw failure;

            boolean dailyQuotaSpent = "EODHD".equals(provider) && http.getStatusCode().equals(HttpStatus.PAYMENT_REQUIRED);
            if (!dailyQuotaSpent && !http.getStatusCode().equals(HttpStatus.TOO_MANY_REQUESTS))
                throw failure;

            var delay = retryAfter(http.getResponseHeaders(), dailyQuotaSpent);
            try {
                delay = recordCooldown(provider, delay);
            } catch (RuntimeException persistenceFailure) {
                failure.addSuppressed(persistenceFailure);
            }
            throw new CoolingDown(provider, delay, failure);
        }
    }

    public static Duration retryDelay(RuntimeException failure, Duration minimum) {
        if (failure instanceof CoolingDown cooldown)
            return cooldown.remaining;

        long maxJitterMs = Math.min(30_000, minimum.toMillis() / 10);
        return minimum.plusMillis(ThreadLocalRandom.current().nextLong(maxJitterMs + 1));
    }

    private Duration remainingCooldown(String provider) {
        long millis = jdbc.sql("""
            select ceil(extract(epoch from (cooldown_until - statement_timestamp())) * 1000)::bigint
            from provider where code = :provider and cooldown_until > statement_timestamp()
            """).param("provider", provider).query(Long.class).optional().orElse(0L);
        return Duration.ofMillis(millis);
    }

    private Duration recordCooldown(String provider, Duration delay) {
        long millis = jdbc.sql("""
            update provider
            set cooldown_until = greatest(cooldown_until, statement_timestamp() + (:delayMs * interval '1 millisecond'))
            where code = :provider
            returning ceil(extract(epoch from (cooldown_until - statement_timestamp())) * 1000)::bigint
            """).param("provider", provider).param("delayMs", delay.toMillis()).query(Long.class).single();
        return Duration.ofMillis(millis);
    }

    private Duration retryAfter(HttpHeaders headers, boolean dailyQuotaSpent) {
        var now = clock.instant();
        var minimum = MIN_COOLDOWN;
        if (dailyQuotaSpent) {
            var nextUtcDay = now.atOffset(ZoneOffset.UTC).toLocalDate().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            minimum = max(minimum, Duration.between(now, nextUtcDay));
        }

        var header = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (header == null || header.isBlank())
            return minimum;

        Duration requested;
        try {
            requested = Duration.ofSeconds(Long.parseLong(header.strip()));
        } catch (NumberFormatException ignored) {
            try {
                requested = Duration.between(now, ZonedDateTime.parse(header.strip(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
            } catch (DateTimeParseException invalidHeader) {
                return minimum;
            }
        }
        return max(minimum, requested.compareTo(MAX_RETRY_AFTER) > 0 ? MAX_RETRY_AFTER : requested);
    }

    private static RestClientResponseException findHttpFailure(Throwable failure) {
        for (var cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof RestClientResponseException http)
                return http;
        }
        return null;
    }

    private static Duration max(Duration a, Duration b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    public static final class CoolingDown extends RuntimeException {
        private final Duration remaining;

        private CoolingDown(String provider, Duration remaining, RuntimeException failure) {
            super("Provider %s is cooling down for %s".formatted(provider, remaining), failure);
            this.remaining = remaining;
        }
    }
}
