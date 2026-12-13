package io.orama.marketdata.securitymaster.refresh.snapshot;

import io.orama.marketdata.dividend.DividendWriter;
import io.orama.marketdata.provider.CorporateIdentityProvider;
import io.orama.marketdata.provider.CorporateSnapshotProvider;
import io.orama.marketdata.provider.DividendProvider;
import io.orama.marketdata.provider.ProviderRequestGuard;
import io.orama.marketdata.provider.model.CorporateIdentity;
import io.orama.marketdata.provider.model.CorporateSnapshot;
import io.orama.marketdata.provider.model.DividendDistribution;
import io.orama.marketdata.provider.yahoo.YahooException;
import io.orama.marketdata.quote.Quote;
import io.orama.marketdata.quote.QuoteRepository;
import io.orama.marketdata.reference.Country;
import io.orama.marketdata.reference.CountryRepository;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.reference.CurrencyRepository;
import io.orama.marketdata.reference.Exchange;
import io.orama.marketdata.reference.ExchangeRepository;
import io.orama.marketdata.reference.Industry;
import io.orama.marketdata.reference.IndustryRepository;
import io.orama.marketdata.securitymaster.corporate.Corporate;
import io.orama.marketdata.securitymaster.corporate.CorporateRepository;
import io.orama.marketdata.securitymaster.instrument.Instrument;
import io.orama.marketdata.securitymaster.instrument.InstrumentRepository;
import io.orama.marketdata.securitymaster.instrument.InstrumentSnapshotRepository;
import io.orama.marketdata.securitymaster.listing.Listing;
import io.orama.marketdata.securitymaster.listing.ListingRepository;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import io.orama.marketdata.securitymaster.refresh.financials.CorporateFinancialsTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

import static io.orama.marketdata.common.validation.Errors.NO_CORPORATE_IDENTITY;

@Component("corporateRefreshSnapshotJob")
@RequiredArgsConstructor
@Slf4j
public class CorporateSnapshotRefreshJob {

    private static final int QUOTE_PRICE_SCALE = 4;

    private final SecurityMasterProperties props;
    private final CorporateRepository corporateRepository;
    private final CorporateIdentityProvider corporateIdentityProvider;
    private final CorporateSnapshotProvider snapshotProvider;
    private final ProviderRequestGuard requestGuard;
    private final IndustryRepository industryRepository;
    private final CountryRepository countryRepository;
    private final InstrumentRepository instrumentRepository;
    private final InstrumentSnapshotRepository instrumentSnapshotRepository;
    private final ListingRepository listingRepository;
    private final CurrencyRepository currencyRepository;
    private final QuoteRepository quoteRepository;
    private final CorporateSnapshotTaskRepository taskRepository;
    private final CorporateSnapshotLeaseHeartbeat leaseHeartbeat;
    private final ExchangeRepository exchangeRepository;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;
    private final DividendProvider dividendProvider;
    private final DividendWriter dividendWriter;

    private final AtomicBoolean running = new AtomicBoolean();
    private final Object claimLock = new Object();
    private final CorporateFinancialsTaskRepository financialsTaskRepository;

    @Scheduled(cron = "${orama.security-master.snapshot.cron}", zone = "UTC", scheduler = "ingestionTaskScheduler")
    public void refresh() {

        if (!running.compareAndSet(false, true)) {
            log.debug("Corporate snapshot batch is already running");
            return;
        }

        try {
            if (requestGuard.isCoolingDown(props.snapshot().provider()))
                return;
            var permits = new Semaphore(props.parallel());
            Set<Long> claimedTaskIds = new HashSet<>();

            try (ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int i = 0; i < props.snapshot().batchSize(); i++)
                    workers.execute(() -> runWorker(permits, claimedTaskIds));
            }

        } finally {
            running.set(false);
        }

    }

    private void runWorker(Semaphore permits, Set<Long> claimedTaskIds) {
        try {
            permits.acquire();

            try {
                claimNextForBatch(claimedTaskIds)
                    .ifPresent(this::processClaim);
            } finally {
                permits.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Corporate snapshot worker interrupted", e);
        } catch (RuntimeException e) {
            log.error("Could no acquire corporate snapshot work", e);
        }
    }

    private Optional<CorporateSnapshotClaim> claimNextForBatch(Set<Long> claimedTaskIds) throws InterruptedException {
        synchronized (claimLock) {
            if (Thread.currentThread().isInterrupted())
                throw new InterruptedException("Interrupted before claiming corporate snapshot work");

            var claim = taskRepository.claimNext(props.snapshot().leaseDuration(), claimedTaskIds);

            claim.ifPresent(value -> claimedTaskIds.add(value.taskId()));
            return claim;
        }
    }

    private void processClaim(CorporateSnapshotClaim claim) {
        try {
            refresh(claim);

            log.info(
                "Corporate snapshot refreshed: task={}, ticker={}, isin={}",
                claim.taskId(),
                claim.ticker(),
                claim.isin()
            );
        } catch (StaleCorporateSnapshotClaimException e) {
            log.warn(
                "Corporate snapshot claim lost: task={}, version={}",
                claim.taskId(),
                claim.claimVersion(),
                e
            );
        } catch (RuntimeException e) {
            log.error(
                "Corporate snapshot refresh failed: task={}, ticker={}, isin={}",
                claim.taskId(),
                claim.ticker(),
                claim.isin(),
                e
            );
            scheduleRetryAfterFailure(claim, ProviderRequestGuard.retryDelay(e, props.snapshot().retryDelay()));
        }
    }

    private void refresh(CorporateSnapshotClaim claim) {
        final String isin = claim.isin();
        final String ticker = claim.ticker();

        try (var heartbeat = leaseHeartbeat.start(claim)) {
            final Exchange exchange = exchangeRepository.findById(claim.exchangeId())
                .orElseThrow(() -> new IllegalStateException("Unknown exchange id: " + claim.exchangeId()));

            final boolean mayCreateInstrument = !instrumentRepository.existsByIsin(isin);

            final Optional<CorporateIdentity> fetchedIdentity;

            if (mayCreateInstrument) {
                fetchedIdentity = requestGuard.fetch("EODHD", () -> corporateIdentityProvider.fetchCorporateIdentity(isin))
                    .filter(identity -> identity.lei() != null || identity.cik() != null);
                if (fetchedIdentity.isEmpty())
                    throw new IllegalStateException(NO_CORPORATE_IDENTITY.formatted(isin));
            } else fetchedIdentity = Optional.empty();

            final CorporateSnapshot snapshot = requestGuard.fetch(props.snapshot().provider(),
                () -> snapshotProvider.fetchSnapshot(ticker, exchange));
            Instant quoteAsOf = snapshot.quote().asOf();
            if (claim.quoteNotBefore() != null && quoteAsOf.isBefore(claim.quoteNotBefore()))
                throw new IllegalStateException("Quote for reused ticker %s predates the observed listing identity %s"
                    .formatted(ticker, claim.quoteNotBefore()));

            Instant oldestAcceptableQuote = clock.instant().minus(props.snapshotMaxQuoteAge());
            if (quoteAsOf.isBefore(oldestAcceptableQuote))
                throw new IllegalStateException("Stale quote for %s: as of %s, oldest acceptable %s"
                    .formatted(ticker, quoteAsOf, oldestAcceptableQuote));

            var dividends = fetchOptionalDividends(claim, exchange);
            heartbeat.finishFetch();

            var transactions = new TransactionTemplate(transactionManager);
            transactions.setTimeout(props.snapshot().persistenceTimeoutSeconds());

            transactions.executeWithoutResult(_ -> {

                taskRepository.lockAndVerify(claim);

                Currency referenceCurrency = requireCurrency(claim.currencyCode());
                Currency quoteCurrency = requireCurrency(snapshot.listing().currency());
                verifyCurrency(referenceCurrency, quoteCurrency, "Provider quote");

                var existingListing = listingRepository.findByTickerAndExchangeAndInstrumentIsin(ticker, exchange, isin);
                Currency listingCurrency = existingListing.map(Listing::getCurrency).orElse(referenceCurrency);
                verifyCurrency(referenceCurrency, listingCurrency, "Stored listing");

                Instrument instrument = instrumentRepository.findByIsin(isin)
                    .map(existing -> {
                        Corporate corporate = corporateRepository.findForUpdateByIsin(isin)
                            .orElseThrow(() -> new IllegalStateException("Corporate not found for instrument " + isin));
                        updateCorporateProfile(corporate, snapshot.profile());
                        return existing;
                    })
                    .orElseGet(() -> {
                        var identity = fetchedIdentity.orElseThrow(() -> new IllegalStateException(NO_CORPORATE_IDENTITY.formatted(isin)));

                        var corporate = resolveCorporate(snapshot, identity);
                        return instrumentRepository.save(new Instrument(isin, corporate));
                    });

                Listing listing = existingListing
                    .orElseGet(() -> listingRepository.save(new Listing(instrument, exchange, listingCurrency, ticker)));
                if (!instrument.getId().equals(listing.getInstrument().getId()))
                    throw new IllegalStateException("Listing %d belongs to another instrument".formatted(listing.getId()));

                storeSharesOutstanding(instrument, snapshot);
                storeQuote(listing, quoteCurrency, snapshot.quote());

                financialsTaskRepository.ensureTaskExists(instrument.getCorporate().getId());

                if (!dividends.isEmpty() && listingRepository.lockDividendSource(listing.getId()).isPresent())
                    dividendWriter.upsert(instrument.getId(), dividends);

                taskRepository.complete(claim, props.snapshot().refreshInterval());

            });

        }

    }

    private List<DividendDistribution> fetchOptionalDividends(CorporateSnapshotClaim claim, Exchange exchange) {
        if (!"YAHOO".equals(props.snapshot().provider()) || claim.quoteNotBefore() != null)
            return List.of();

        try {
            return requestGuard.fetch(props.snapshot().provider(),
                () -> dividendProvider.fetchDividends(claim.ticker(), exchange));
        } catch (YahooException | RestClientException | ProviderRequestGuard.CoolingDown failure) {
            log.warn("Dividend history unavailable: task={}, ticker={}", claim.taskId(), claim.ticker(), failure);
            return List.of();
        }
    }

    private void scheduleRetryAfterFailure(CorporateSnapshotClaim claim, Duration delay) {
        boolean interrupted = Thread.interrupted();

        try {
            if (!taskRepository.scheduleRetry(claim, delay))
                log.debug(
                    "Corporate snapshot retry ignored for superseded claim: task={}, version={}",
                    claim.taskId(),
                    claim.claimVersion()
                );
        } catch (RuntimeException e) {
            log.error(
                "Could not schedule corporate snapshot retry; recovery will rely on lease expiry: task={}, version={}",
                claim.taskId(),
                claim.claimVersion(),
                e
            );
        } finally {
            if (interrupted)
                Thread.currentThread().interrupt();
        }
    }

    private void updateCorporateProfile(Corporate corporate, CorporateSnapshot.Profile profile) {
        if (profile == null) return;

        String name = profile.name();
        if (StringUtils.isNotBlank(name))
            corporate.updateName(name);

        String countryName = profile.country();
        if (StringUtils.isNotBlank(countryName)) {
            Country country = countryRepository.findByNameOrLabel(countryName.strip())
                .orElseThrow(() -> new IllegalStateException("Unsupported country: " + countryName));
            corporate.updateCountry(country);
        }

        String industryName = profile.industry();
        if (StringUtils.isNotBlank(industryName)) {
            Industry industry = industryRepository.findByNameOrLabel(industryName.strip())
                .orElseThrow(() -> new IllegalStateException("Unsupported industry: " + industryName));
            corporate.updateIndustry(industry);
        }
    }

    private Corporate resolveCorporate(CorporateSnapshot snapshot, CorporateIdentity identity) {
        final String lei = identity.lei();
        final String cik = identity.cik();

        return corporateRepository.findByIdentifiers(lei, cik)
            .map(
                corporate -> {
                    if (lei != null && corporate.getLei() != null && !lei.equals(corporate.getLei()))
                        throw new IllegalStateException("Conflicting LEI for corporate " + corporate.getId());
                    if (cik != null && corporate.getCik() != null && !cik.equals(corporate.getCik()))
                        throw new IllegalStateException("Conflicting CIC for corporate " + corporate.getId());

                    if (lei != null && corporate.getLei() == null)
                        corporate.assignLei(lei);
                    if (cik != null && corporate.getCik() == null)
                        corporate.assignCik(cik);

                    updateCorporateProfile(corporate, snapshot.profile());

                    return corporate;
                })
            .orElseGet(() -> createCorporate(snapshot, identity));
    }

    private Corporate createCorporate(
        CorporateSnapshot snapshot,
        CorporateIdentity identity
    ) {
        final String lei = identity.lei();
        final String cik = identity.cik();
        final var profile = snapshot.profile();
        final String name = profile.name();

        Corporate corporate;

        if (lei != null && cik != null)
            corporate = Corporate.identifiedByLeiAndCik(name, lei, cik);
        else if (lei != null)
            corporate = Corporate.identifiedByLei(name, lei);
        else
            corporate = Corporate.identifiedByCik(name, cik);

        Industry industry = industryRepository.findByNameOrLabel(profile.industry())
            .orElseThrow(() -> new IllegalStateException("Unknown industry: " + profile.industry()));
        corporate.updateIndustry(industry);

        Country country = countryRepository.findByNameOrLabel(profile.country())
            .orElseThrow(() -> new IllegalStateException("Unknown country: " + profile.country()));
        corporate.updateCountry(country);

        return corporateRepository.save(corporate);
    }

    private Currency requireCurrency(String code) {
        return currencyRepository.findById(code)
            .orElseThrow(() -> new IllegalStateException("Unsupported trading currency: " + code));
    }

    private static void verifyCurrency(Currency expected, Currency actual, String source) {
        if (!expected.getRootCurrency().equals(actual.getRootCurrency()))
            throw new IllegalStateException("%s currency %s does not match reference currency %s"
                .formatted(source, actual.getCode(), expected.getCode()));
    }

    private void createInstrumentSnapshot(Instrument instrument, Long shares, Instant timestamp) {
        if (shares <= 0)
            throw new IllegalStateException("Invalid shares outstanding for " + instrument.getIsin());
        var asOfDate = LocalDate.ofInstant(timestamp, ZoneOffset.UTC);
        int inserted = instrumentSnapshotRepository.insertIfAbsent(instrument.getId(), asOfDate, shares);
        if (inserted == 0) {
            var stored = instrumentSnapshotRepository.findByInstrumentAndAsOfDate(instrument, asOfDate)
                .orElseThrow(() -> new IllegalStateException("Conflicting snapshot disappeared for " + instrument.getIsin()));
            if (!shares.equals(stored.getSharesOutstanding()))
                log.warn("Conflicting shares outstanding for {} on {}: kept{}, received {}",
                    instrument.getIsin(), asOfDate, stored.getSharesOutstanding(), shares
                );
        }
    }

    private void storeQuote(Listing listing, Currency quoteCurrency, CorporateSnapshot.Quote data) {
        OffsetDateTime asOf = data.asOf().atOffset(ZoneOffset.UTC);

        Quote quote = new Quote(listing, data.price(), asOf, data.dayHigh(), data.dayLow(), data.yearHigh(), data.yearLow());
        if (data.changePercent() != null)
            quote.updateChangePercent(data.changePercent());

        Currency listingCurrency = listing.getCurrency();
        quoteRepository.insertIfAbsent(
            listing.getId(),
            asOf,
            toListingAmount(quote.getPrice(), quoteCurrency, listingCurrency),
            toListingAmount(quote.getDayLow(), quoteCurrency, listingCurrency),
            toListingAmount(quote.getDayHigh(), quoteCurrency, listingCurrency),
            toListingAmount(quote.getFiftyTwoWeekLow(), quoteCurrency, listingCurrency),
            toListingAmount(quote.getFiftyTwoWeekHigh(), quoteCurrency, listingCurrency),
            quote.getChangePercent()
        );
    }

    private static BigDecimal toListingAmount(BigDecimal amount, Currency quoteCurrency, Currency listingCurrency) {
        return amount == null ? null : quoteCurrency.toRootAmount(amount)
            .divide(listingCurrency.getFactor(), QUOTE_PRICE_SCALE, RoundingMode.HALF_UP);
    }

    private void storeSharesOutstanding(Instrument instrument, CorporateSnapshot snapshot) {
        Optional.ofNullable(snapshot.valuation())
            .map(CorporateSnapshot.Valuation::sharesOutstanding)
            .filter(
                shares -> instrumentSnapshotRepository.findLatestByInstrument(instrument)
                    .map(latest -> !shares.equals(latest.getSharesOutstanding()))
                    .orElse(true))
            .ifPresent(shares -> createInstrumentSnapshot(instrument, shares, snapshot.timestamp()));
    }

}
