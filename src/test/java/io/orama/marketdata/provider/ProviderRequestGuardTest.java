package io.orama.marketdata.provider;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;

@JdbcTest(properties = {
    "spring.datasource.url=jdbc:tc:postgresql:18.3:///provider_cooldown",
    "spring.datasource.username=",
    "spring.datasource.password="
})
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@AutoConfigureTestDatabase(replace = NONE)
@Transactional(propagation = NOT_SUPPORTED)
@DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)
class ProviderRequestGuardTest {

    @Test
    void sharesAnHttpDateCooldownAcrossWorkersWithoutPausingOtherProviders(
        @Autowired DataSource dataSource,
        @Autowired JdbcClient jdbc
    ) {
        var clock = Clock.fixed(Instant.parse("2026-01-01T21:00:00Z"), ZoneOffset.UTC);
        var requests = new ProviderRequestGuard(dataSource, clock);
        var anotherWorker = new ProviderRequestGuard(dataSource, clock);
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, "Thu, 01 Jan 2026 23:00:00 GMT");
        var failure = HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Rate limited", headers, null, null);
        var before = databaseNow(jdbc);

        assertThatThrownBy(() -> requests.fetch("YAHOO", () -> {
            throw failure;
        })).isInstanceOf(ProviderRequestGuard.CoolingDown.class).hasCause(failure);

        assertThat(cooldownUntil(jdbc, "YAHOO")).isBetween(before.plusHours(2), databaseNow(jdbc).plusHours(2));
        assertThatThrownBy(() -> anotherWorker.fetch("YAHOO", () -> {
            throw new AssertionError("Cooling-down provider was called");
        })).isInstanceOf(ProviderRequestGuard.CoolingDown.class);
        assertThat(anotherWorker.fetch("EODHD", () -> "available")).isEqualTo("available");
    }

    @Test
    void pausesEodhdUntilItsUtcQuotaResetOnAQuotaFailure(
        @Autowired DataSource dataSource,
        @Autowired JdbcClient jdbc
    ) {
        var clock = Clock.fixed(Instant.parse("2026-01-01T21:00:00Z"), ZoneOffset.UTC);
        var requests = new ProviderRequestGuard(dataSource, clock);
        var failure = HttpClientErrorException.create(HttpStatus.PAYMENT_REQUIRED, "Daily quota", HttpHeaders.EMPTY, null, null);
        var before = databaseNow(jdbc);

        assertThatThrownBy(() -> requests.fetch("EODHD", () -> {
            throw new IllegalStateException("Provider request failed", failure);
        })).isInstanceOf(ProviderRequestGuard.CoolingDown.class).hasRootCause(failure);

        assertThat(cooldownUntil(jdbc, "EODHD")).isBetween(before.plusHours(3), databaseNow(jdbc).plusHours(3));
    }

    private static OffsetDateTime databaseNow(JdbcClient jdbc) {
        return jdbc.sql("select statement_timestamp()").query(OffsetDateTime.class).single();
    }

    private static OffsetDateTime cooldownUntil(JdbcClient jdbc, String provider) {
        return jdbc.sql("select cooldown_until from provider where code = :provider")
            .param("provider", provider).query(OffsetDateTime.class).single();
    }
}
