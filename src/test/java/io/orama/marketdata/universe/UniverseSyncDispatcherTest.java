package io.orama.marketdata.universe;

import io.orama.marketdata.provider.eodhd.EodhdClient;
import io.orama.marketdata.provider.model.ProviderListing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

@SpringBootTest(webEnvironment = NONE, properties = {
    "spring.datasource.url=jdbc:tc:postgresql:19.0:///universe_service",
    "spring.datasource.username=",
    "spring.datasource.password=",
    "orama.universe.enabled=false",
    "orama.universe.provider=EODHD",
    "orama.universe.retry-delay=PT17M",
    "orama.providers.eodhd.token=",
    "orama.security-master.snapshot.cron=-",
    "orama.security-master.statement.cron=-"
})
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)
class UniverseSyncDispatcherTest {

    @MockitoBean
    private EodhdClient eodhd;

    @Test
    void emptyMarketResponsePreservesListingAndSchedulesRetry(
        @Autowired UniverseSyncDispatcher universe,
        @Autowired MarketClaimRepository claims,
        @Autowired UniverseProperties properties,
        @Autowired JdbcClient jdbc
    ) {
        var claim = claims.claimNext(properties.provider(), properties.leaseDuration()).orElseThrow();
        var existingListing = jdbc.sql("""
            insert into universe_listing (exchange_id, ticker, isin, currency)
            select exchange_id, 'TEST', 'US0000000010', 'USD'
            from provider_market_exchange
            where provider_market_id = :marketId
            order by exchange_id
            limit 1
            returning id, exchange_id, ticker, isin, currency
            """).param("marketId", claim.marketId()).query().singleRow();
        when(eodhd.fetchListings(claim.marketCode())).thenReturn(Set.of());

        universe.process(claim);

        verify(eodhd).fetchListings(claim.marketCode());
        assertThat(jdbc.sql("select id, exchange_id, ticker, isin, currency from universe_listing")
            .query().singleRow()).isEqualTo(existingListing);

        var task = jdbc.sql("""
            select lease_until, last_success_at,
                   next_run_at between last_attempted_at + interval '17 minutes'
                                   and statement_timestamp() + interval '17 minutes 30 seconds' as retry_delay_applied
            from universe_discovery_task
            where id = :taskId
            """).param("taskId", claim.taskId()).query().singleRow();
        assertThat(task).containsEntry("lease_until", null)
            .containsEntry("last_success_at", null)
            .containsEntry("retry_delay_applied", true);
    }

    @Test
    void rateLimitSchedulesRetryAndLogsOnlySafeDiagnostics(
        @Autowired UniverseSyncDispatcher universe,
        @Autowired MarketClaimRepository claims,
        @Autowired UniverseProperties properties,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        var claim = claims.claimNext(properties.provider(), properties.leaseDuration()).orElseThrow();
        var token = "dummy-eodhd-ingestion-token";
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new EodhdClient(builder, "https://eodhd.test", token);
        server.expect(queryParam("api_token", token)).andRespond(request -> withStatus(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, "7200")
            .body(request.getURI().toString())
            .createResponse(request));
        when(eodhd.fetchListings(claim.marketCode())).thenAnswer(invocation -> client.fetchListings(claim.marketCode()));

        universe.process(claim);

        server.verify();
        assertThat(output.getAll())
            .contains("Universe synchronization failed market=" + claim.marketCode(), "HTTP 429", "cooling down")
            .doesNotContain(token, "api_token=");
        assertThat(jdbc.sql("""
            select task.lease_until, task.last_success_at,
                   provider.cooldown_until between task.last_attempted_at + interval '2 hours'
                                                and statement_timestamp() + interval '2 hours' as cooldown_applied,
                   task.next_run_at between provider.cooldown_until
                                        and provider.cooldown_until + interval '30 seconds' as retry_tracks_cooldown
              from universe_discovery_task task cross join provider
             where task.id = :taskId and provider.code = 'EODHD'
            """).param("taskId", claim.taskId()).query().singleRow())
            .containsEntry("lease_until", null)
            .containsEntry("last_success_at", null)
            .containsEntry("cooldown_applied", true)
            .containsEntry("retry_tracks_cooldown", true);
    }

    @Test
    void syncsBothProviderListsAndRetiresOnlyTheConfirmedDelisting(
        @Autowired UniverseSyncDispatcher universe,
        @Autowired MarketClaimRepository claims,
        @Autowired UniverseProperties properties,
        @Autowired JdbcClient jdbc
    ) {
        jdbc.sql("""
            insert into universe_listing (exchange_id, ticker, isin, currency)
            select id, 'DELISTED', 'US0000000010', 'USD' from exchange where mic = 'XNYS'
            """).update();
        jdbc.sql("""
            update universe_discovery_task task set next_run_at = statement_timestamp() - interval '1 day'
            from provider_market market where market.id = task.provider_market_id and market.code = 'US'
            """).update();
        var claim = claims.claimNext(properties.provider(), properties.leaseDuration()).orElseThrow();
        assertThat(claim.marketCode()).isEqualTo("US");
        when(eodhd.fetchListings("US")).thenReturn(Set.of(
            new ProviderListing("ACTIVE", "US0000000028", "NYSE", "USD")
        ));
        when(eodhd.fetchDelistedListings("US")).thenReturn(Set.of(
            new ProviderListing("DELISTED", "US0000000010", "NYSE", "USD")
        ));

        universe.process(claim);

        assertThat(jdbc.sql("select ticker from universe_listing").query(String.class).list()).containsExactly("ACTIVE");
        assertThat(readSchedule(jdbc, claim.taskId()).get("lease_until")).isNull();
    }

    @Test
    void staleWorkerCannotRescheduleTaskHeldBySuccessor(
        @Autowired MarketClaimRepository claims,
        @Autowired UniverseProperties properties,
        @Autowired JdbcClient jdbc
    ) {
        var original = claims.claimNext(properties.provider(), properties.leaseDuration()).orElseThrow();
        // Expire the lease and make this task due ahead of the other seeded markets.
        int updated = jdbc.sql("""
            update universe_discovery_task
            set lease_until = statement_timestamp() - interval '1 second',
                next_run_at = statement_timestamp() - interval '1 day'
            where id = :taskId
            """).param("taskId", original.taskId()).update();
        assertThat(updated).isEqualTo(1);

        var successor = claims.claimNext(properties.provider(), properties.leaseDuration()).orElseThrow();
        assertThat(successor.taskId()).isEqualTo(original.taskId());
        assertThat(successor.claimVersion()).isGreaterThan(original.claimVersion());
        var successorSchedule = readSchedule(jdbc, successor.taskId());
        assertThat(successorSchedule.get("lease_until")).isNotNull();

        assertThat(claims.scheduleRetry(original, properties.retryDelay())).isFalse();

        assertThat(readSchedule(jdbc, successor.taskId())).isEqualTo(successorSchedule);
    }

    private static Map<String, Object> readSchedule(JdbcClient jdbc, long taskId) {
        return jdbc.sql("""
            select claim_version, lease_until, next_run_at
            from universe_discovery_task
            where id = :taskId
            """).param("taskId", taskId).query().singleRow();
    }
}
