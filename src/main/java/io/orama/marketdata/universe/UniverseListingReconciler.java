package io.orama.marketdata.universe;

import io.orama.marketdata.provider.model.ProviderListing;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.reference.CurrencyRepository;
import io.orama.marketdata.reference.Exchange;
import io.orama.marketdata.reference.ExchangeIdentifier;
import io.orama.marketdata.reference.ExchangeIdentifierRepository;
import io.orama.marketdata.securitymaster.refresh.snapshot.CorporateSnapshotTaskKey;
import io.orama.marketdata.securitymaster.refresh.snapshot.CorporateSnapshotTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.orama.marketdata.common.validation.ValidationPatterns.ISIN;
import static io.orama.marketdata.securitymaster.listing.Listing.TICKER_MAX_LENGTH;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;
import static org.springframework.util.CollectionUtils.isEmpty;

@Service("universeSyncService")
@RequiredArgsConstructor
@Slf4j
public class UniverseListingReconciler {

    private final UniverseProperties props;
    private final CurrencyRepository currencyRepository;
    private final ExchangeIdentifierRepository exchangeIdentifierRepository;
    private final UniverseListingRepository universeListingRepository;
    private final ProviderMarketRepository providerMarketRepository;
    private final MarketClaimRepository claimRepository;
    private final CorporateSnapshotTaskRepository snapshotTaskRepository;

    @Transactional(timeoutString = "${orama.universe.reconciliation-timeout-seconds:120}")
    public void reconcile(MarketClaim claim, Set<ProviderListing> received, Set<ProviderListing> delisted) {

        if (isEmpty(received))
            throw new IllegalArgumentException("Cannot reconcile an empty universe listing");

        claimRepository.lockAndVerify(claim);

        var market = providerMarketRepository.findForReconciliation(claim.marketId())
            .orElseThrow(() -> new IllegalStateException("Provider market not found: " + claim.marketId()));

        Map<String, Currency> currencyByCode = loadCurrencies();
        Map<String, Exchange> exchangeByCode = loadExchanges(market);

        if (isEmpty(exchangeByCode))
            throw new IllegalStateException("No supported exchange configured for provider market " + market.getCode());

        Set<Exchange> supportedExchanges = new HashSet<>(exchangeByCode.values());
        Map<Key, UniverseListing> existingByKey = loadExistingListings(supportedExchanges);

        var changes = planChanges(received, delisted, exchangeByCode, currencyByCode, existingByKey);

        List<CorporateSnapshotTaskKey> affectedKeys = Stream.of(
            changes.inserts().stream(),
            changes.updates().stream().map(ListingUpdate::listing),
            changes.retirements().stream()
        )
            .flatMap(identity())
            .map(listing -> new CorporateSnapshotTaskKey(listing.getExchange().getId(), listing.getTicker()))
            .distinct()
            .toList();

        snapshotTaskRepository.invalidateAndEnsureTasks(affectedKeys);

        changes.updates().forEach(update -> update.listing().updateReferenceData(update.reference().isin(), update.reference().currency()));
        universeListingRepository.saveAll(changes.inserts());

        if (!changes.retirements().isEmpty())
            universeListingRepository.deleteAllInBatch(changes.retirements());

        universeListingRepository.flush();

        claimRepository.complete(claim, props.refreshInterval());

        log.info(
            "Universe reconciled for provider market {}: received={}, inserted={}, updated={}, retired={}",
            market.getCode(),
            received.size(),
            changes.inserts().size(),
            changes.updates().size(),
            changes.retirements().size()
        );

    }

    private Map<String, Currency> loadCurrencies() {
        var currencies = currencyRepository.findAll()
            .stream()
            .collect(toMap(Currency::getCode, identity()));

        if (currencies.isEmpty())
            throw new IllegalStateException("No currency found");

        return currencies;
    }

    private Map<String, Exchange> loadExchanges(ProviderMarket market) {
        Set<Exchange> exchanges = market.getExchanges();
        if (isEmpty(exchanges))
            throw new IllegalStateException("No exchange configured for provider market " + market.getCode());

        var identifiers = exchangeIdentifierRepository.findByProviderAndExchangeIn(
            market.getProvider(),
            exchanges
        );

        var supportedExchangeIds = identifiers.stream()
            .map(ExchangeIdentifier::getExchange)
            .map(Exchange::getId)
            .collect(toSet());

        Set<Exchange> unsupportedExchanges = exchanges.stream()
            .filter(exchange -> !supportedExchangeIds.contains(exchange.getId()))
            .collect(toSet());

        if (!isEmpty(unsupportedExchanges))
            log.warn(
                "Missing exchange identifiers for provider market {} and exchanges {}",
                market.getCode(),
                unsupportedExchanges.stream().map(Exchange::getMic).toList()
            );

        return identifiers.stream()
            .collect(toMap(
                ExchangeIdentifier::getProviderCode,
                ExchangeIdentifier::getExchange
            ));
    }

    private Map<Key, UniverseListing> loadExistingListings(Set<Exchange> exchanges) {
        return universeListingRepository.findByExchangeIn(exchanges)
            .stream()
            .collect(toMap(
                listing -> Key.of(listing.getExchange(), listing.getTicker()),
                identity()
            ));
    }

    private ChangeSet planChanges(
        Set<ProviderListing> received,
        Set<ProviderListing> delisted,
        Map<String, Exchange> exchangesByCode,
        Map<String, Currency> currencyByCode,
        Map<Key, UniverseListing> existingByKey
    ) {
        var identified = identifyListings(received, exchangesByCode);

        var duplicates = findDuplicateKeys(identified);

        if (!duplicates.isEmpty())
            log.warn("Duplicate universe listing keys found: {}", duplicates);

        var seen = identified.stream()
            .map(ResolvedListing::key)
            .collect(toSet());

        List<UniverseListing> inserts = new ArrayList<>();
        List<ListingUpdate> updates = new ArrayList<>();
        boolean hasUsableListing = false;

        for (ResolvedListing listing : identified) {
            if (duplicates.contains(listing.key()))
                continue;

            var resolvedReference = resolveReferenceData(listing.dto, currencyByCode);
            if (resolvedReference.isEmpty())
                continue;

            hasUsableListing = true;
            var reference = resolvedReference.get();
            UniverseListing existing = existingByKey.get(listing.key());

            if (existing == null)
                inserts.add(new UniverseListing(listing.ticker, reference.isin(), listing.exchange(), reference.currency()));
            else if (!Objects.equals(existing.getIsin(), reference.isin()) || !Objects.equals(existing.getCurrency().getCode(), reference.currency().getCode()))
                updates.add(new ListingUpdate(existing, reference));
        }

        if (!hasUsableListing)
            throw new IllegalStateException("Universe response contains no usable active listings");

        return new ChangeSet(
            List.copyOf(inserts),
            List.copyOf(updates),
            findConfirmedDelistings(delisted, exchangesByCode, existingByKey, seen)
        );
    }

    private static List<UniverseListing> findConfirmedDelistings(
        Set<ProviderListing> delisted,
        Map<String, Exchange> exchangesByCode,
        Map<Key, UniverseListing> existingByKey,
        Set<Key> activeKeys
    ) {
        Set<UniverseListing> retirements = new HashSet<>();
        for (var listing : delisted) {
            var exchange = exchangesByCode.get(normalize(listing.exchange()));
            if (exchange == null)
                continue;

            var key = Key.of(exchange, normalize(listing.ticker()));
            var existing = existingByKey.get(key);
            if (existing != null && !activeKeys.contains(key) && existing.getIsin().equals(normalize(listing.isin())))
                retirements.add(existing);
        }
        return List.copyOf(retirements);
    }

    private static Set<Key> findDuplicateKeys(List<ResolvedListing> resolvedListing) {
        return resolvedListing.stream()
            .collect(Collectors.groupingBy(
                ResolvedListing::key,
                Collectors.counting()
            ))
            .entrySet()
            .stream()
            .filter(entry -> entry.getValue() > 1)
            .map(Map.Entry::getKey)
            .collect(toSet());
    }

    private List<ResolvedListing> identifyListings(
        Set<ProviderListing> received,
        Map<String, Exchange> exchangesByCode
    ) {
        return received.stream()
            .map(listing -> resolveListing(listing, exchangesByCode))
            .flatMap(Optional::stream)
            .toList();
    }

    private Optional<ResolvedListing> resolveListing(
        ProviderListing listing,
        Map<String, Exchange> exchangesByCode
    ) {
        if (listing == null)
            return Optional.empty();

        var exchangeCode = normalize(listing.exchange());
        var ticker = normalize(listing.ticker());

        var violation = findIdentityViolation(exchangeCode, ticker, exchangesByCode);

        if (violation.isPresent()) {
            logSkipped(listing, violation.get());
            return Optional.empty();
        }

        return Optional.of(
            new ResolvedListing(listing, exchangesByCode.get(exchangeCode), ticker)
        );
    }

    private static String normalize(String value) {
        return isNotBlank(value)
            ? value.strip().toUpperCase(Locale.ROOT)
            : EMPTY;
    }

    private static Optional<String> findIdentityViolation(
        String exchange,
        String ticker,
        Map<String, Exchange> exchangeByCode
    ) {
        if (isBlank(exchange))
            return Optional.of("exchange not provided");

        if (!exchangeByCode.containsKey(exchange))
            return Optional.of("exchange %s not supported".formatted(exchange));

        if (isBlank(ticker))
            return Optional.of("ticker not provided");

        if (ticker.length() > TICKER_MAX_LENGTH)
            return Optional.of(
                "ticker %s exceeds maximum length of %d".formatted(
                    ticker,
                    TICKER_MAX_LENGTH
                )
            );

        return Optional.empty();
    }

    private static void logSkipped(ProviderListing dto, String reason) {
        log.warn("Skipped universe listing {}: {}", dto, reason);
    }

    private Optional<ReferenceData> resolveReferenceData(
        ProviderListing listing,
        Map<String, Currency> currencyByCode
    ) {
        var isin = normalize(listing.isin());
        var currency = normalize(listing.currency());

        var violation = findReferenceDataViolation(isin, currency, currencyByCode);
        if (violation.isPresent()) {
            logSkipped(listing, violation.get());
            return Optional.empty();
        }

        return Optional.of(
            new ReferenceData(isin, currencyByCode.get(currency))
        );
    }

    private static Optional<String> findReferenceDataViolation(
        String isin,
        String currency,
        Map<String, Currency> currencyByCode
    ) {
        if (isBlank(isin))
            return Optional.of("ISIN not provided");

        if (!ISIN.matcher(isin).matches())
            return Optional.of("invalid ISIN %s".formatted(isin));

        if (isBlank(currency))
            return Optional.of("Currency not provided");

        if (!currencyByCode.containsKey(currency))
            return Optional.of("Currency %s not supported".formatted(currency));

        return Optional.empty();
    }

    private record ChangeSet(
        List<UniverseListing> inserts,
        List<ListingUpdate> updates,
        List<UniverseListing> retirements
    ) {
    }

    private record ListingUpdate(
        UniverseListing listing,
        ReferenceData reference
    ) {
    }

    private record ResolvedListing(
        ProviderListing dto,
        Exchange exchange,
        String ticker
    ) {
        Key key() {
            return Key.of(exchange, ticker);
        }
    }

    private record ReferenceData(
        String isin,
        Currency currency
    ) {
    }

    private record Key(
        Long exchangeId,
        String ticker
    ) {
        static Key of(Exchange exchange, String ticker) {
            return new Key(exchange.getId(), ticker);
        }
    }
}
