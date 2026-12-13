package io.orama.marketdata.universe;

import io.orama.marketdata.data.dto.UniverseListingDto;
import io.orama.marketdata.securitymaster.refresh.snapshot.CorporateSnapshotClaim;
import io.orama.marketdata.securitymaster.refresh.snapshot.CorporateSnapshotTaskRepository;
import io.orama.marketdata.securitymaster.refresh.snapshot.StaleCorporateSnapshotClaimException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD;

@SpringBootTest(webEnvironment = NONE, properties = {
    "spring.datasource.url=jdbc:tc:postgresql:18.3:///universe_sync",
    "spring.datasource.username=",
    "spring.datasource.password=",
    "spring.datasource.hikari.maximum-pool-size=2",
    "orama.universe.enabled=false",
    "orama.universe.provider=EODHD",
    "orama.providers.eodhd.token=",
    "orama.security-master.snapshot.cron=-",
    "orama.security-master.statement.cron=-"
})
@DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)
class UniverseSyncServiceTest {

    @Test
    void unknownExchangeSuppressesDeletionsButAllowsValidUpdates(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired JdbcClient jdbc
    ) {
        jdbc.sql("""
            insert into universe_listing (ticker, exchange_id, currency, isin)
            select fixtures.ticker, exchange.id, 'USD', fixtures.isin
            from exchange cross join (values
                ('UPDATED', 'US0000000010'),
                ('OMITTED', 'US0000000028')
            ) as fixtures(ticker, isin)
            where exchange.mic = 'XNYS'
            """).update();
        var claim = claimUsMarket(claims, jdbc);

        sync.reconcile(claim, Set.of(
            new UniverseListingDto("UPDATED", "US0000000036", "NYSE", "USD"),
            new UniverseListingDto("UNMAPPED", "US0000000044", "UNKNOWN", "USD")
        ), Set.of());

        var listings = jdbc.sql("select ticker, isin from universe_listing")
            .query((rs, _) -> tuple(rs.getString("ticker"), rs.getString("isin"))).list();
        assertThat(listings).containsExactlyInAnyOrder(
            tuple("UPDATED", "US0000000036"),
            tuple("OMITTED", "US0000000028")
        );

        var task = jdbc.sql("select last_success_at, lease_until from universe_discovery_task where id = :id")
            .param("id", claim.taskId()).query().singleRow();
        assertThat(task.get("last_success_at")).isNotNull();
        assertThat(task.get("lease_until")).isNull();
    }

    @Test
    void wellFormedPartialFeedPreservesOmittedListingAndOtherVenues(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired JdbcClient jdbc
    ) {
        int seededListings = jdbc.sql("""
            insert into universe_listing (ticker, exchange_id, currency, isin)
            select fixtures.ticker, exchange.id, fixtures.currency, fixtures.isin
            from (values
                ('XNYS', 'RETAINED', 'USD', 'US0000000010'),
                ('XNYS', 'SHARED', 'USD', 'US0000000028'),
                ('XNAS', 'SHARED', 'USD', 'US0000000036'),
                ('XTSE', 'SHARED', 'CAD', 'CA0000000012')
            ) as fixtures(mic, ticker, currency, isin)
            join exchange on exchange.mic = fixtures.mic
            """).update();
        assertThat(seededListings).isEqualTo(4);

        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(
            new UniverseListingDto("RETAINED", "US0000000010", "NYSE", "USD"),
            new UniverseListingDto("SHARED", "US0000000036", "NASDAQ", "USD")
        ), Set.of());

        var listings = jdbc.sql("""
            select exchange.mic, listing.ticker, listing.isin, listing.currency
            from universe_listing listing
            join exchange on exchange.id = listing.exchange_id
            """).query((rs, _) -> tuple(
                rs.getString("mic"), rs.getString("ticker"), rs.getString("isin"), rs.getString("currency")
            )).list();
        assertThat(listings).containsExactlyInAnyOrder(
            tuple("XNYS", "RETAINED", "US0000000010", "USD"),
            tuple("XNYS", "SHARED", "US0000000028", "USD"),
            tuple("XNAS", "SHARED", "US0000000036", "USD"),
            tuple("XTSE", "SHARED", "CA0000000012", "CAD")
        );
    }

    @Test
    void retiresOnlyAnExactDelistingWithoutConflictingActiveEvidence(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired CorporateSnapshotTaskRepository snapshotTasks,
        @Autowired JdbcClient jdbc
    ) {
        var retired = new UniverseListingDto("DELISTED", "US0000000010", "NYSE", "USD");
        var active = new UniverseListingDto("ACTIVE", "US0000000028", "NYSE", "USD");
        var reused = new UniverseListingDto("REUSED", "US0000000036", "NYSE", "USD");
        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(retired), Set.of());
        var inFlight = snapshotTasks.claimNext(Duration.ofMinutes(5), Set.of()).orElseThrow();
        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(retired, active, reused), Set.of());

        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(active), Set.of(
            new UniverseListingDto(" delisted ", retired.isin(), " nyse ", null),
            active,
            new UniverseListingDto(reused.ticker(), "US0000000044", "NYSE", null),
            new UniverseListingDto(reused.ticker(), null, "NYSE", "USD"),
            new UniverseListingDto(reused.ticker(), reused.isin(), "NASDAQ", "USD")
        ));

        assertThat(jdbc.sql("select ticker from universe_listing").query(String.class).list())
            .containsExactlyInAnyOrder(active.ticker(), reused.ticker());
        assertThat(snapshotTasks.release(inFlight)).isFalse();
    }

    @Test
    void conflictingNormalizedListingsPreserveStoredReferenceDataAndSuppressDeletions(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired JdbcClient jdbc
    ) {
        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(
            new UniverseListingDto("AMBIGUOUS", "US0000000010", "NYSE", "USD"),
            new UniverseListingDto("OMITTED", "US0000000028", "NYSE", "USD"),
            new UniverseListingDto("UPDATED", "US0000000036", "NYSE", "USD")
        ), Set.of());

        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(
            new UniverseListingDto("AMBIGUOUS", "US0000000044", "NYSE", "USD"),
            new UniverseListingDto(" ambiguous ", "US0000000051", " nyse ", "USD"),
            new UniverseListingDto("UPDATED", "US0000000069", "NYSE", "USD")
        ), Set.of());

        var listings = jdbc.sql("select ticker, isin from universe_listing")
            .query((rs, _) -> tuple(rs.getString("ticker"), rs.getString("isin"))).list();
        assertThat(listings).containsExactlyInAnyOrder(
            tuple("AMBIGUOUS", "US0000000010"),
            tuple("OMITTED", "US0000000028"),
            tuple("UPDATED", "US0000000069")
        );
    }

    @Test
    void unknownCurrencyPreservesIdentifiedAndOmittedListings(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired JdbcClient jdbc
    ) {
        var matched = new UniverseListingDto("MATCHED", "US0000000010", "NYSE", "USD");
        var omitted = new UniverseListingDto("OMITTED", "US0000000028", "NYSE", "USD");
        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(matched, omitted), Set.of());

        var listingQuery = "select id, ticker, isin, currency from universe_listing order by ticker";
        var originals = jdbc.sql(listingQuery).query().listOfRows();
        assertThat(originals).extracting(listing -> listing.get("ticker")).containsExactly("MATCHED", "OMITTED");
        var invalidUpdate = new UniverseListingDto(matched.ticker(), "US0000000036", matched.exchange(), "ZZZ");

        var claim = claimUsMarket(claims, jdbc);
        assertThatThrownBy(() -> sync.reconcile(claim, Set.of(invalidUpdate), Set.of(omitted)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("no usable active listings");

        assertThat(jdbc.sql(listingQuery).query().listOfRows()).isEqualTo(originals);
    }

    @Test
    void failedCommitRestoresOmittedListingAndRollsBackSnapshotTasks(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired JdbcClient jdbc
    ) {
        var original = jdbc.sql("""
            insert into universe_listing (ticker, exchange_id, currency, isin)
            select 'OMITTED', id, 'USD', 'US0000000010' from exchange where mic = 'XNYS'
            returning id, ticker, isin
            """).query().singleRow();
        // The delete can run, but PostgreSQL rejects it at commit while this reference remains.
        jdbc.sql("""
            create table test_listing_reference (
                listing_id bigint primary key,
                constraint test_listing_still_referenced foreign key (listing_id)
                    references universe_listing(id) deferrable initially deferred
            )
            """).update();
        jdbc.sql("insert into test_listing_reference (listing_id) values (:listingId)")
            .param("listingId", original.get("id")).update();
        var claim = claimUsMarket(claims, jdbc);
        var replacement = new UniverseListingDto("REPLACEMENT", "US0000000028", "NYSE", "USD");

        var delisted = new UniverseListingDto("OMITTED", "US0000000010", "NYSE", "USD");
        assertThatThrownBy(() -> sync.reconcile(claim, Set.of(replacement), Set.of(delisted)))
            .hasRootCauseInstanceOf(SQLException.class)
            .hasStackTraceContaining("test_listing_still_referenced");

        assertThat(jdbc.sql("select id, ticker, isin from universe_listing").query().singleRow()).isEqualTo(original);
        assertThat(jdbc.sql("select id from corporate_snapshot_task").query(Long.class).list()).isEmpty();
        var task = jdbc.sql("select last_success_at, lease_until from universe_discovery_task where id = :id")
            .param("id", claim.taskId()).query().singleRow();
        assertThat(task.get("last_success_at")).isNull();
        assertThat(task.get("lease_until")).isNotNull();
    }

    @Test
    void snapshotWriteRejectsClaimAfterReconciliationChangesIsin(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired CorporateSnapshotTaskRepository snapshotTasks,
        @Autowired JdbcClient jdbc,
        @Autowired PlatformTransactionManager transactionManager
    ) {
        var original = new UniverseListingDto("TEST", "US0000000010", "NYSE", "USD");
        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(original), Set.of());
        var snapshotClaim = snapshotTasks.claimNext(Duration.ofMinutes(5), Set.of()).orElseThrow();
        assertThat(snapshotClaim.isin()).isEqualTo(original.isin());

        var snapshotWrite = new TransactionTemplate(transactionManager);
        snapshotWrite.setTimeout(15);
        snapshotWrite.executeWithoutResult(_ -> snapshotTasks.lockAndVerify(snapshotClaim));

        var correction = new UniverseListingDto(
            original.ticker(), "US0000000028", original.exchange(), original.currency()
        );
        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(correction), Set.of());

        assertThat(readIsin(jdbc, snapshotClaim)).isEqualTo(correction.isin());
        assertThatThrownBy(() -> snapshotWrite.executeWithoutResult(_ -> snapshotTasks.lockAndVerify(snapshotClaim)))
            .isInstanceOf(StaleCorporateSnapshotClaimException.class);
        assertThat(snapshotTasks.release(snapshotClaim)).isFalse();
        assertThat(snapshotTasks.claimNext(Duration.ofMinutes(5), Set.of()).orElseThrow().isin())
            .isEqualTo(correction.isin());
    }

    @Test
    void reconciliationWaitsForSnapshotWriteBeforeChangingListing(
        @Autowired UniverseSyncService sync,
        @Autowired UniverseClaimRepository claims,
        @Autowired CorporateSnapshotTaskRepository snapshotTasks,
        @Autowired JdbcClient jdbc,
        @Autowired PlatformTransactionManager transactionManager
    ) {
        var original = new UniverseListingDto("TEST", "US0000000010", "NYSE", "USD");
        sync.reconcile(claimUsMarket(claims, jdbc), Set.of(original), Set.of());
        var snapshotClaim = snapshotTasks.claimNext(Duration.ofMinutes(5), Set.of()).orElseThrow();
        var marketClaim = claimUsMarket(claims, jdbc);
        var correction = new UniverseListingDto("TEST", "US0000000028", "NYSE", "USD");
        var snapshotWrite = new TransactionTemplate(transactionManager);
        snapshotWrite.setTimeout(15);
        var reconciliationWrite = new TransactionTemplate(transactionManager);
        reconciliationWrite.setTimeout(15);

        try (var worker = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory())) {
            var reconciliation = snapshotWrite.execute(_ -> {
                snapshotTasks.lockAndVerify(snapshotClaim);
                int snapshotPid = backendPid(jdbc);
                var reconciliationPid = new CompletableFuture<Integer>();
                var pending = worker.submit(() -> reconciliationWrite.executeWithoutResult(_ -> {
                    reconciliationPid.complete(backendPid(jdbc));
                    sync.reconcile(marketClaim, Set.of(correction), Set.of());
                }));

                await("PostgreSQL reports reconciliation waiting for the snapshot transaction")
                    .pollInSameThread()
                    .atMost(Duration.ofSeconds(8))
                    .failFast("Reconciliation finished while the snapshot transaction held the lock", pending::isDone)
                    .until(() -> {
                        var pid = reconciliationPid.getNow(null);
                        return pid != null && jdbc.sql("select :snapshotPid = any(pg_blocking_pids(:reconciliationPid))")
                            .param("snapshotPid", snapshotPid).param("reconciliationPid", pid)
                            .query(Boolean.class).single();
                    });

                // A NOWAIT lock also checks that reconciliation has not locked the listing ahead of the snapshot task.
                var lockedIsin = jdbc.sql("""
                    select isin from universe_listing
                    where exchange_id = :exchangeId and ticker = :ticker
                    for update nowait
                    """).param("exchangeId", snapshotClaim.exchangeId()).param("ticker", snapshotClaim.ticker())
                    .query(String.class).single();
                assertThat(lockedIsin).isEqualTo(original.isin());
                snapshotTasks.complete(snapshotClaim, Duration.ofDays(7));
                return pending;
            });

            assertThat(reconciliation).succeedsWithin(Duration.ofSeconds(10));
        }

        assertThat(readIsin(jdbc, snapshotClaim)).isEqualTo(correction.isin());
    }

    private static int backendPid(JdbcClient jdbc) {
        return jdbc.sql("select pg_backend_pid()").query(Integer.class).single();
    }

    private static String readIsin(JdbcClient jdbc, CorporateSnapshotClaim claim) {
        return jdbc.sql("""
            select isin from universe_listing where exchange_id = :exchangeId and ticker = :ticker
            """).param("exchangeId", claim.exchangeId()).param("ticker", claim.ticker())
            .query(String.class).single();
    }

    private static MarketClaim claimUsMarket(UniverseClaimRepository claims, JdbcClient jdbc) {
        // Prioritize the US task over the other markets seeded by Flyway.
        jdbc.sql("""
            update universe_discovery_task task
            set next_run_at = statement_timestamp() - interval '1 day'
            from provider_market market join provider on provider.id = market.provider_id
            where task.provider_market_id = market.id and provider.code = 'EODHD' and market.code = 'US'
            """).update();
        var claim = claims.claimNext("EODHD", Duration.ofMinutes(5)).orElseThrow();
        assertThat(claim.marketCode()).isEqualTo("US");
        return claim;
    }
}
