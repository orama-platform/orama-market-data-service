package io.orama.marketdata.securitymaster.refresh.snapshot;

import io.orama.marketdata.provider.eodhd.EodhdClient;
import io.orama.marketdata.provider.model.CorporateIdentity;
import io.orama.marketdata.provider.model.CorporateSnapshot;
import io.orama.marketdata.provider.model.DividendDistribution;
import io.orama.marketdata.provider.model.ProviderListing;
import io.orama.marketdata.provider.yahoo.YahooClient;
import io.orama.marketdata.provider.yahoo.YahooException;
import io.orama.marketdata.provider.yahoo.YahooResponseMapper;
import io.orama.marketdata.provider.yahoo.quotesummary.YahooQuoteSummaryResponse;
import io.orama.marketdata.quote.Quote;
import io.orama.marketdata.quote.QuoteRepository;
import io.orama.marketdata.reference.Exchange;
import io.orama.marketdata.universe.MarketClaimRepository;
import io.orama.marketdata.universe.UniverseListingReconciler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD;

@SpringBootTest(webEnvironment = NONE, properties = {
    "spring.datasource.url=jdbc:tc:postgresql:18.3:///snapshot_job",
    "spring.datasource.username=",
    "spring.datasource.password=",
    "orama.universe.enabled=false",
    "orama.universe.provider=EODHD",
    "orama.providers.eodhd.token=",
    "orama.security-master.snapshot.cron=-",
    "orama.security-master.snapshot.batch-size=1",
    "orama.security-master.snapshot-max-quote-age=P3D",
    "orama.security-master.statement.cron=-"
})
@DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)
@Isolated("Temporarily changes the JVM default time zone to verify UTC date assignment")
class CorporateSnapshotRefreshJobTest {

    private static final Instant EVALUATION_TIME = Instant.parse("2026-01-03T15:00:00Z");

    @MockitoBean
    private Clock clock;

    @MockitoBean
    private YahooClient yahoo;

    @MockitoBean
    private EodhdClient eodhd;

    @BeforeEach
    void setClock() {
        when(clock.instant()).thenReturn(EVALUATION_TIME);
    }

    @Test
    void skipsASuccessfulSnapshotUntilItsNextScheduledRefresh(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = Instant.parse("2026-01-02T15:00:00Z");
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshotAt(asOf, asOf, 1_000_000L));

        job.refresh();
        job.refresh();

        assertTaskCompleted(jdbc, 1);
        verify(yahoo).fetchSnapshot(eq("TEST"), any(Exchange.class));
        assertThat(jdbc.sql("""
            select next_run_at = last_success_at + interval '168 hours' from corporate_snapshot_task
            """).query(Boolean.class).single()).isTrue();
    }

    @Test
    void processesOnlyTheConfiguredBatchOfDueListingsPerDispatch(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        jdbc.sql("update corporate_snapshot_task set next_run_at = statement_timestamp() - interval '1 hour'").update();
        jdbc.sql("""
            with queued_listing as (
                insert into universe_listing (exchange_id, ticker, isin, currency)
                select exchange_id, 'OTHER', isin, currency from universe_listing where ticker = 'TEST'
                returning exchange_id, ticker
            )
            insert into corporate_snapshot_task (exchange_id, ticker)
            select exchange_id, ticker from queued_listing
            """).update();
        var asOf = Instant.parse("2026-01-02T15:00:00Z");
        var snapshot = snapshotAt(asOf, asOf, 1_000_000L);
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshot);
        when(yahoo.fetchSnapshot(eq("OTHER"), any(Exchange.class))).thenReturn(snapshot);

        job.refresh();

        assertThat(jdbc.sql("select ticker from corporate_snapshot_task where last_success_at is not null")
            .query(String.class).list()).containsExactly("TEST");

        job.refresh();

        assertThat(jdbc.sql("select ticker from corporate_snapshot_task where last_success_at is not null")
            .query(String.class).list()).containsExactlyInAnyOrder("TEST", "OTHER");
    }

    @Test
    void delaysAThrottledTaskAndPausesYahooUntilRetryAfter(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = Instant.parse("2026-01-02T15:00:00Z");
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, "3600");
        var throttled = HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Rate limited", headers, null, null);
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class)))
            .thenThrow(throttled).thenReturn(snapshotAt(asOf, asOf, 1_000_000L));

        job.refresh();

        var task = jdbc.sql("""
            select lease_until, last_success_at,
                   next_run_at >= last_attempted_at + interval '1 hour' as retry_after_applied
            from corporate_snapshot_task
            """).query().singleRow();
        assertThat(task).containsEntry("lease_until", null).containsEntry("last_success_at", null)
            .containsEntry("retry_after_applied", true);

        makeSnapshotDue(jdbc);
        job.refresh();
        verify(yahoo).fetchSnapshot(eq("TEST"), any(Exchange.class));

        jdbc.sql("update provider set cooldown_until = statement_timestamp() where code = 'YAHOO'").update();
        job.refresh();
        assertTaskCompleted(jdbc, 2);
        verify(yahoo, times(2)).fetchSnapshot(eq("TEST"), any(Exchange.class));
    }

    @Test
    void replayingSameSnapshotCompletesWithoutDuplicatingStoredRecords(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc,
        @Autowired QuoteRepository quotes
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = Instant.parse("2026-01-02T15:00:00Z");
        var snapshot = snapshotAt(asOf, asOf, 1_000_000L);
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshot);

        job.refresh();

        assertTaskCompleted(jdbc, 1);
        var original = readStoredSnapshot(jdbc);
        assertThat(original).containsEntry("cik", "0000000001").containsEntry("shares_outstanding", 1_000_000L);
        assertThat((BigDecimal) original.get("price")).isEqualByComparingTo(snapshot.quote().price());
        assertThat(jdbc.sql("select count(*) from dividend").query(Long.class).single()).isZero();

        makeSnapshotDue(jdbc);
        job.refresh();

        assertTaskCompleted(jdbc, 2);
        assertThat(readStoredSnapshot(jdbc)).isEqualTo(original);
        assertThat(jdbc.sql("select count(*) from dividend").query(Long.class).single()).isZero();

        var listingId = (Long) original.get("listing_id");
        var marketTime = asOf.atOffset(ZoneOffset.UTC);
        var evaluationTime = marketTime.plusDays(1);
        assertThat(quotes.findFirstByListingIdAndAsOfTsBetweenOrderByAsOfTsDesc(listingId, marketTime, evaluationTime))
            .map(Quote::getAsOfTs).contains(marketTime);
        assertThat(quotes.findFirstByListingIdAndAsOfTsBetweenOrderByAsOfTsDesc(
            listingId, marketTime.plusSeconds(1), evaluationTime
        )).isEmpty();
        assertThat(quotes.findFirstByListingIdAndAsOfTsBetweenOrderByAsOfTsDesc(
            listingId, marketTime.minusDays(1), marketTime.minusSeconds(1)
        )).isEmpty();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void staleQuoteKeepsPriorSuccessAndSchedulesRetry(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = EVALUATION_TIME.minus(Duration.ofDays(3));
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshotAt(asOf, asOf, 1_000_000L));

        job.refresh();
        assertTaskCompleted(jdbc, 1);
        var original = readStoredSnapshot(jdbc);
        var priorSuccess = jdbc.sql("select last_success_at from corporate_snapshot_task")
            .query(OffsetDateTime.class).single();

        when(clock.instant()).thenReturn(EVALUATION_TIME.plusSeconds(1));
        makeSnapshotDue(jdbc);
        job.refresh();

        assertThat(output.getAll()).contains("Stale quote for TEST");
        var task = jdbc.sql("""
            select claim_version, lease_until, last_success_at = :priorSuccess as prior_success_preserved,
                   next_run_at between last_attempted_at + interval '15 minutes'
                                   and statement_timestamp() + interval '15 minutes 30 seconds' as retry_delay_applied
            from corporate_snapshot_task
            """).param("priorSuccess", priorSuccess).query().singleRow();
        assertThat(task).containsEntry("claim_version", 2L)
            .containsEntry("lease_until", null)
            .containsEntry("prior_success_preserved", true)
            .containsEntry("retry_delay_applied", true);
        assertThat(readStoredSnapshot(jdbc)).isEqualTo(original);
    }

    @Test
    void storesPartialYahooQuoteWithMissingFieldsAsNull(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var response = JsonMapper.builder().build().readValue("""
            {
              "quoteSummary": {
                "result": [{
                  "price": {
                    "symbol": "TEST",
                    "shortName": "Test Issuer",
                    "currency": "USD",
                    "exchange": "NYQ",
                    "exchangeName": "NYSE",
                    "regularMarketPrice": { "raw": 125.50 },
                    "regularMarketTime": 1767366000
                  },
                  "summaryProfile": { "country": "United States", "industry": "Software - Infrastructure" },
                  "summaryDetail": { "dayHigh": { "raw": 126 }, "fiftyTwoWeekLow": { "raw": 90 } }
                }]
              }
            }
            """, YahooQuoteSummaryResponse.class);
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class)))
            .thenReturn(YahooResponseMapper.toSnapshot("TEST", List.of("NYQ"), response));

        job.refresh();

        assertTaskCompleted(jdbc, 1);
        var quote = jdbc.sql("""
            select price, day_low, day_high, fifty_two_week_low, fifty_two_week_high, change_percent from quote
            """).query().singleRow();
        assertThat((BigDecimal) quote.get("price")).isEqualByComparingTo("125.50");
        assertThat((BigDecimal) quote.get("day_high")).isEqualByComparingTo("126");
        assertThat((BigDecimal) quote.get("fifty_two_week_low")).isEqualByComparingTo("90");
        assertThat(quote)
            .containsEntry("day_low", null)
            .containsEntry("fifty_two_week_high", null)
            .containsEntry("change_percent", null);
    }

    @Test
    void convertsMinorUnitQuoteAndRangesToTheListingCurrency(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc, "XLON", "GBP");
        var asOf = Instant.parse("2026-01-02T15:00:00Z");
        var snapshot = snapshotAt(asOf, asOf, 1_000_000L);
        var quote = snapshot.quote();
        var minorUnitQuote = new CorporateSnapshot.Quote(
            new BigDecimal("125.505"), quote.dayLow(), quote.dayHigh(), quote.yearLow(), quote.yearHigh(),
            quote.changePercent(), quote.volume(), quote.asOf()
        );
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(new CorporateSnapshot(
            snapshot.timestamp(), snapshot.profile(), new CorporateSnapshot.Listing("GBX", "LSE"),
            minorUnitQuote, snapshot.dividend(), snapshot.valuation()
        ));

        job.refresh();

        assertTaskCompleted(jdbc, 1);
        var stored = jdbc.sql("""
            select trading_currency, price, day_low, day_high, fifty_two_week_low, fifty_two_week_high, change_percent
            from quote join listing on listing.id = quote.listing_id
            """).query().singleRow();
        assertThat(stored).containsEntry("trading_currency", "GBP");
        assertThat((BigDecimal) stored.get("price")).isEqualByComparingTo("1.2551");
        assertThat((BigDecimal) stored.get("day_low")).isEqualByComparingTo("1.23");
        assertThat((BigDecimal) stored.get("day_high")).isEqualByComparingTo("1.26");
        assertThat((BigDecimal) stored.get("fifty_two_week_low")).isEqualByComparingTo("0.90");
        assertThat((BigDecimal) stored.get("fifty_two_week_high")).isEqualByComparingTo("1.30");
        assertThat((BigDecimal) stored.get("change_percent")).isEqualByComparingTo("0.02");
        assertThat(jdbc.sql("select count(*) from dividend").query(Long.class).single()).isZero();
    }

    @Test
    void preservesExistingMinorUnitListingAndConvertsMajorUnitQuoteIntoItsDenomination(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc, "XLON", "GBX");
        var firstAsOf = Instant.parse("2026-01-02T15:00:00Z");
        var secondAsOf = firstAsOf.plusSeconds(60);
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(
            withQuoteCurrency(snapshotAt(firstAsOf, firstAsOf, 1_000_000L), "GBX"),
            withQuoteCurrency(snapshotAt(secondAsOf, secondAsOf, 1_000_000L), "GBP")
        );
        job.refresh();
        assertTaskCompleted(jdbc, 1);
        jdbc.sql("update universe_listing set currency = 'GBP' where ticker = 'TEST'").update();

        makeSnapshotDue(jdbc);
        job.refresh();

        assertTaskCompleted(jdbc, 2);
        assertThat(jdbc.sql("select trading_currency from listing").query(String.class).single()).isEqualTo("GBX");
        assertThat(jdbc.sql("select price from quote order by as_of_ts").query(BigDecimal.class).list())
            .usingElementComparator(BigDecimal::compareTo)
            .containsExactly(new BigDecimal("125.50"), new BigDecimal("12550"));
    }

    @ParameterizedTest
    @CsvSource({"USD, EUR", "EUR, EUR"})
    void rejectsCurrencyMismatchAndPreservesExistingQuote(
        String referenceCurrency,
        String quoteCurrency,
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var firstAsOf = Instant.parse("2026-01-02T15:00:00Z");
        var secondAsOf = firstAsOf.plusSeconds(60);
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(
            snapshotAt(firstAsOf, firstAsOf, 1_000_000L),
            withQuoteCurrency(snapshotAt(secondAsOf, secondAsOf, 1_000_000L), quoteCurrency)
        );
        job.refresh();
        assertTaskCompleted(jdbc, 1);
        var original = readStoredSnapshot(jdbc);
        jdbc.sql("update universe_listing set currency = :currency where ticker = 'TEST'")
            .param("currency", referenceCurrency).update();

        makeSnapshotDue(jdbc);
        job.refresh();

        assertThat(readStoredSnapshot(jdbc)).isEqualTo(original);
        var task = jdbc.sql("""
            select claim_version, lease_until, last_success_at < last_attempted_at as failed_latest_claim
            from corporate_snapshot_task where ticker = 'TEST'
            """).query().singleRow();
        assertThat(task).containsEntry("claim_version", 2L)
            .containsEntry("failed_latest_claim", true)
            .containsEntry("lease_until", null);
    }

    @Test
    void storedListingWithoutAnActiveUniverseEntryCannotBeClaimed(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired CorporateSnapshotTaskRepository snapshotTasks,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = Instant.parse("2026-01-02T15:00:00Z");
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshotAt(asOf, asOf, 1_000_000L));
        job.refresh();
        assertTaskCompleted(jdbc, 1);
        var original = readStoredSnapshot(jdbc);

        jdbc.sql("delete from universe_listing where ticker = 'TEST'").update();
        makeSnapshotDue(jdbc);

        assertThat(snapshotTasks.claimNext(Duration.ofMinutes(5), Set.of())).isEmpty();
        assertThat(readStoredSnapshot(jdbc)).isEqualTo(original);
    }

    @Test
    void reusedTickerRejectsOldQuoteAndStoresFreshQuoteUnderTheNewInstrument(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired UniverseListingReconciler universe,
        @Autowired MarketClaimRepository marketClaims,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var oldAsOf = Instant.parse("2026-01-02T15:00:00Z");
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshotAt(oldAsOf, oldAsOf, 1_000_000L));
        job.refresh();
        var original = readStoredSnapshot(jdbc);

        jdbc.sql("""
            update universe_discovery_task task set next_run_at = statement_timestamp() - interval '1 day'
            from provider_market market where market.id = task.provider_market_id and market.code = 'US'
            """).update();
        var market = marketClaims.claimNext("EODHD", Duration.ofMinutes(5)).orElseThrow();
        assertThat(market.marketCode()).isEqualTo("US");
        var replacement = new ProviderListing("TEST", "US0000000028", "NYSE", "USD");
        universe.reconcile(market, Set.of(replacement), Set.of());
        var observed = jdbc.sql("select identity_changed_at from universe_listing where ticker = 'TEST'")
            .query(OffsetDateTime.class).single().toInstant();
        var staleAsOf = observed.minusSeconds(1);
        var freshAsOf = observed.plusSeconds(1);
        when(clock.instant()).thenReturn(freshAsOf);
        when(eodhd.fetchCorporateIdentity(replacement.isin()))
            .thenReturn(Optional.of(new CorporateIdentity(null, "0000000002")));
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(
            snapshotAt(observed, staleAsOf, 2_000_000L),
            snapshotAt(observed, freshAsOf, 2_000_000L)
        );

        job.refresh();

        assertThat(jdbc.sql("select count(*) from listing").query(Long.class).single()).isEqualTo(1L);
        assertThat(readStoredSnapshot(jdbc)).isEqualTo(original);

        makeSnapshotDue(jdbc);
        job.refresh();

        assertThat(readStoredSnapshot(jdbc)).isEqualTo(original);
        var quotes = jdbc.sql("""
            select i.isin, q.listing_id, q.as_of_ts
            from quote q join listing l on l.id = q.listing_id join instrument i on i.id = l.instrument_id
            order by q.as_of_ts
            """).query((rs, _) -> Map.entry(rs.getString("isin"), rs.getObject("as_of_ts", OffsetDateTime.class).toInstant()))
            .list();
        assertThat(quotes).containsExactly(Map.entry("US0000000010", oldAsOf), Map.entry(replacement.isin(), freshAsOf));
    }

    @Test
    void recordsSharesOutstandingOnDistinctUtcDatesAcrossMidnight(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var quoteAsOf = Instant.parse("2026-01-02T21:00:00Z");
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(
            snapshotAt(Instant.parse("2026-01-02T23:59:00Z"), quoteAsOf, 1_000_000L),
            snapshotAt(Instant.parse("2026-01-03T00:01:00Z"), quoteAsOf, 1_050_000L)
        );

        var originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            job.refresh();
            assertTaskCompleted(jdbc, 1);
            makeSnapshotDue(jdbc);
            job.refresh();
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }

        assertTaskCompleted(jdbc, 2);
        var shares = jdbc.sql("""
            select as_of_date, shares_outstanding from instrument_snapshot order by as_of_date
            """).query((rs, _) -> tuple(rs.getObject("as_of_date", LocalDate.class), rs.getLong("shares_outstanding")))
            .list();
        assertThat(shares).containsExactly(
            tuple(LocalDate.of(2026, 1, 2), 1_000_000L),
            tuple(LocalDate.of(2026, 1, 3), 1_050_000L)
        );
    }

    @Test
    void keepsFirstSharesObservationWhenLaterSnapshotDisagreesOnSameUtcDate(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var quoteAsOf = Instant.parse("2026-01-02T15:00:00Z");
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(
            snapshotAt(Instant.parse("2026-01-02T15:05:00Z"), quoteAsOf, 1_000_000L),
            snapshotAt(Instant.parse("2026-01-02T16:05:00Z"), quoteAsOf, 1_050_000L)
        );

        job.refresh();

        assertTaskCompleted(jdbc, 1);
        var original = readStoredSnapshot(jdbc);
        assertThat(original).containsEntry("shares_outstanding", 1_000_000L);

        makeSnapshotDue(jdbc);
        job.refresh();

        assertTaskCompleted(jdbc, 2);
        assertThat(readStoredSnapshot(jdbc)).isEqualTo(original);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void invalidQuoteRollsBackSnapshotWritesAndReleasesLease(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = Instant.parse("2026-01-02T15:00:00Z");
        var snapshot = snapshotAt(asOf, asOf, 1_000_000L);
        var quote = snapshot.quote();
        var invalidQuote = new CorporateSnapshot.Quote(
            new BigDecimal("-1.00"), quote.dayLow(), quote.dayHigh(), quote.yearLow(), quote.yearHigh(),
            quote.changePercent(), quote.volume(), quote.asOf()
        );
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(new CorporateSnapshot(
            snapshot.timestamp(), snapshot.profile(), snapshot.listing(), invalidQuote,
            snapshot.dividend(), snapshot.valuation()
        ));

        job.refresh();

        assertThat(output.getAll()).contains("price must not be negative");
        var rowCounts = jdbc.sql("""
            select (select count(*) from corporate) as issuers,
                   (select count(*) from instrument) as instruments,
                   (select count(*) from listing) as listings,
                   (select count(*) from instrument_snapshot) as share_counts,
                   (select count(*) from quote) as quotes,
                   (select count(*) from corporate_financials_task) as financials_tasks
            """).query().singleRow();
        assertThat(rowCounts).allSatisfy((records, count) -> assertThat(count).as(records).isEqualTo(0L));

        var task = jdbc.sql("""
            select claim_version, last_success_at, lease_until from corporate_snapshot_task where ticker = 'TEST'
            """).query().singleRow();
        assertThat(task).containsEntry("claim_version", 1L)
            .containsEntry("last_success_at", null)
            .containsEntry("lease_until", null);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void persistsValidDividendsAndIgnoresInvalidEntriesDuringSnapshotRefresh(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = EVALUATION_TIME.minus(Duration.ofDays(1));
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshotAt(asOf, asOf, 1_000_000L));
        var exDate = LocalDate.of(2025, 12, 15);
        var pence = distribution(exDate, "27.869999", "GBX");
        var pounds = distribution(exDate, "0.27869999", "GBP");
        var usd = distribution(exDate.minusMonths(3), "0.125", "USD");
        when(yahoo.fetchDividends(eq("TEST"), any(Exchange.class)))
            .thenReturn(List.of(pence, pounds, usd))
            .thenReturn(List.of(pence, usd))
            .thenReturn(List.of(
                distribution(exDate, "0.28", "GBP"),
                distribution(exDate.minusMonths(3), "0.13", "USD"),
                distribution(exDate.minusMonths(3), "0.14", "USD"),
                distribution(exDate, "1", "ZZZ"),
                distribution(exDate.plusDays(1), "0.00000000000001", "GBP")
            ))
            .thenThrow(new YahooException("Malformed chart response"));

        job.refresh();
        assertTaskCompleted(jdbc, 1);
        var initial = jdbc.sql("select id, updated_at from dividend where currency = 'GBP'").query().singleRow();
        assertThat(dividendRate(jdbc, "GBP")).isEqualByComparingTo("0.27869999");

        makeSnapshotDue(jdbc);
        job.refresh();
        assertTaskCompleted(jdbc, 2);
        assertThat(jdbc.sql("select id, updated_at from dividend where currency = 'GBP'").query().singleRow())
            .isEqualTo(initial);

        makeSnapshotDue(jdbc);
        job.refresh();
        assertTaskCompleted(jdbc, 3);
        assertThat(dividendRate(jdbc, "GBP")).isEqualByComparingTo("0.28");
        assertThat(dividendRate(jdbc, "USD")).isEqualByComparingTo("0.125");
        assertThat(output.getAll()).contains("unsupported currency ZZZ", "Skipping conflicting dividends",
            "amount exceeds stored precision");

        makeSnapshotDue(jdbc);
        job.refresh();
        assertTaskCompleted(jdbc, 4);
        assertThat(dividendRate(jdbc, "GBP")).isEqualByComparingTo("0.28");
        assertThat(jdbc.sql("select count(*) from dividend").query(Long.class).single()).isEqualTo(2);
        assertThat(output.getAll()).contains("Dividend history unavailable");
    }

    @Test
    void rollsBackDividendsWhenSnapshotCompletionFails(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        enqueueTestIssuer(jdbc);
        var asOf = EVALUATION_TIME.minus(Duration.ofDays(1));
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshotAt(asOf, asOf, 1_000_000L));
        when(yahoo.fetchDividends(eq("TEST"), any(Exchange.class)))
            .thenReturn(List.of(distribution(LocalDate.of(2025, 12, 15), "0.25", "USD")));
        jdbc.sql("alter table corporate_snapshot_task add check (last_success_at is null)").update();

        job.refresh();

        assertThat(jdbc.sql("select count(*) from dividend").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("select count(*) from quote").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("select lease_until is null from corporate_snapshot_task").query(Boolean.class).single())
            .isTrue();
    }

    @Test
    void supersededSnapshotClaimCannotPersistFetchedDividends(
        @Autowired CorporateSnapshotRefreshJob job,
        @Autowired CorporateSnapshotTaskRepository tasks,
        @Autowired JdbcClient jdbc
    ) throws Exception {
        enqueueTestIssuer(jdbc);
        var asOf = EVALUATION_TIME.minus(Duration.ofDays(1));
        when(yahoo.fetchSnapshot(eq("TEST"), any(Exchange.class))).thenReturn(snapshotAt(asOf, asOf, 1_000_000L));
        var started = new CountDownLatch(1);
        var proceed = new CountDownLatch(1);
        when(yahoo.fetchDividends(eq("TEST"), any(Exchange.class))).thenAnswer(_ -> {
            started.countDown();
            assertThat(proceed.await(10, SECONDS)).isTrue();
            return List.of(distribution(LocalDate.of(2025, 12, 15), "0.25", "USD"));
        });

        try (var workers = Executors.newSingleThreadExecutor()) {
            var worker = workers.submit(job::refresh);
            try {
                assertThat(started.await(10, SECONDS)).isTrue();
                assertThat(tasks.claimNext(Duration.ofMinutes(5), Set.of())).isEmpty();
                jdbc.sql("update corporate_snapshot_task set lease_until = statement_timestamp() - interval '1 second'")
                    .update();
                assertThat(tasks.claimNext(Duration.ofMinutes(5), Set.of())).isPresent();
            } finally {
                proceed.countDown();
            }
            worker.get(10, SECONDS);
        }

        assertThat(jdbc.sql("select count(*) from dividend").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("select lease_until > statement_timestamp() from corporate_snapshot_task")
            .query(Boolean.class).single()).isTrue();
    }

    private static DividendDistribution distribution(LocalDate date, String amount, String currency) {
        return new DividendDistribution(date, new BigDecimal(amount), currency);
    }

    private static BigDecimal dividendRate(JdbcClient jdbc, String currency) {
        return jdbc.sql("select rate from dividend where currency = :currency").param("currency", currency)
            .query(BigDecimal.class).single();
    }

    private void enqueueTestIssuer(JdbcClient jdbc) {
        enqueueTestIssuer(jdbc, "XNYS", "USD");
    }

    private static void makeSnapshotDue(JdbcClient jdbc) {
        jdbc.sql("update corporate_snapshot_task set next_run_at = statement_timestamp() where ticker = 'TEST'").update();
    }

    private void enqueueTestIssuer(JdbcClient jdbc, String mic, String currency) {
        jdbc.sql("""
            with queued_listing as (
                insert into universe_listing (exchange_id, ticker, isin, currency)
                select id, 'TEST', 'US0000000010', :currency from exchange where mic = :mic
                returning exchange_id, ticker
            )
            insert into corporate_snapshot_task (exchange_id, ticker)
            select exchange_id, ticker from queued_listing
            """).param("currency", currency).param("mic", mic).update();
        when(eodhd.fetchCorporateIdentity("US0000000010"))
            .thenReturn(Optional.of(new CorporateIdentity(null, "0000000001")));
    }

    private static CorporateSnapshot withQuoteCurrency(CorporateSnapshot snapshot, String currency) {
        return new CorporateSnapshot(
            snapshot.timestamp(), snapshot.profile(), new CorporateSnapshot.Listing(currency, snapshot.listing().exchange()),
            snapshot.quote(), snapshot.dividend(), snapshot.valuation()
        );
    }

    private static CorporateSnapshot snapshotAt(Instant timestamp, Instant quoteAsOf, long sharesOutstanding) {
        return new CorporateSnapshot(
            timestamp,
            new CorporateSnapshot.Profile("Test Issuer", "United States", "Software - Infrastructure", "Technology"),
            new CorporateSnapshot.Listing("USD", "NYSE"),
            new CorporateSnapshot.Quote(new BigDecimal("125.50"), new BigDecimal("123"), new BigDecimal("126"),
                new BigDecimal("90"), new BigDecimal("130"), new BigDecimal("0.02"), 100L, quoteAsOf),
            new CorporateSnapshot.Dividend(new BigDecimal("0.25"), null, LocalDate.of(2025, 12, 15), null, null),
            new CorporateSnapshot.Valuation(null, null, sharesOutstanding, null, null)
        );
    }

    private static void assertTaskCompleted(JdbcClient jdbc, long claimVersion) {
        var task = jdbc.sql("""
            select claim_version, lease_until, last_success_at >= last_attempted_at as completed_current_claim
            from corporate_snapshot_task
            where ticker = 'TEST'
            """).query().singleRow();
        assertThat(task).containsEntry("claim_version", claimVersion)
            .containsEntry("lease_until", null)
            .containsEntry("completed_current_claim", true);
    }

    private static Map<String, Object> readStoredSnapshot(JdbcClient jdbc) {
        return jdbc.sql("""
            select corporate.id as corporate_id, corporate.cik, instrument.id as instrument_id,
                   listing.id as listing_id, quote.id as quote_id, quote.price, quote.as_of_ts,
                   shares.id as shares_id, shares.shares_outstanding, shares.as_of_date,
                   financials.id as financials_task_id
            from corporate
            join instrument on instrument.corporate_id = corporate.id
            join listing on listing.instrument_id = instrument.id
            join quote on quote.listing_id = listing.id
            join instrument_snapshot shares on shares.instrument_id = instrument.id
            join corporate_financials_task financials on financials.corporate_id = corporate.id
            where corporate.cik = '0000000001' and listing.ticker = 'TEST'
            """).query().singleRow();
    }
}
