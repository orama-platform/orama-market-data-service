package io.orama.marketdata.provider.eodhd;

import io.orama.marketdata.provider.CorporateIdentityProvider;
import io.orama.marketdata.provider.UniverseProvider;
import io.orama.marketdata.provider.model.CorporateIdentity;
import io.orama.marketdata.provider.model.ProviderListing;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static io.orama.marketdata.common.validation.ValidationPatterns.ISIN;
import static io.orama.marketdata.common.validation.DomainChecks.notBlank;
import static io.orama.marketdata.common.validation.DomainChecks.validRegex;

@Slf4j
@Component
public class EodhdClient implements UniverseProvider, CorporateIdentityProvider {

    private static final String SYMBOL_LIST_PATH = "/api/exchange-symbol-list/{exchange}";
    private static final String ID_MAPPING_PATH = "/api/id-mapping";

    private final RestClient restClient;
    private final String token;

    public EodhdClient(
        RestClient.Builder builder,
        @Value("${orama.providers.eodhd.base-url}") String baseUrl,
        @Value("${orama.providers.eodhd.token:}") String token
    ) {
        this.restClient = builder
            .baseUrl(notBlank(baseUrl, "baseUrl")).build();
        this.token = token;
    }

    @Override
    public Set<ProviderListing> fetchListings(String marketCode) {
        return fetchListings(marketCode, false);
    }

    @Override
    public Set<ProviderListing> fetchDelistedListings(String marketCode) {
        return fetchListings(marketCode, true);
    }

    private Set<ProviderListing> fetchListings(String marketCode, boolean delisted) {
        String validatedMarketCode = notBlank(marketCode, "marketCode");

        log.debug(
            "Fetching EODHD listings for market code {}",
            validatedMarketCode
        );

        List<EodhdListing> listings = fetch(
            uriBuilder -> buildListingsUri(validatedMarketCode, delisted, uriBuilder),
            new ParameterizedTypeReference<>() {},
            "Failed to fetch %slistings for market code %s".formatted(delisted ? "delisted " : "", validatedMarketCode)
        );

        if (listings == null)
            throw new EodhdClientException("EODHD returned no response for market code %s".formatted(validatedMarketCode));

        log.debug("Fetched {} EODHD listings for market code {}", listings.size(), validatedMarketCode);

        if (listings.stream().anyMatch(Objects::isNull))
            throw new EodhdClientException("EODHD returned a null listing for market code %s".formatted(validatedMarketCode));

        return listings.stream()
            .map(EodhdResponseMapper::toUniverseListing)
            .collect(Collectors.toSet());
    }

    private URI buildListingsUri(String exchange, boolean delisted, UriBuilder uriBuilder) {
        var builder = uriBuilder
            .path(SYMBOL_LIST_PATH)
            .queryParam("fmt", "json")
            .queryParam("type", "stock");

        if (delisted)
            builder.queryParam("delisted", 1);

        if (StringUtils.isNotBlank(token))
            builder.queryParam("api_token", token);

        return builder.build(exchange);
    }

    @Override
    public Optional<CorporateIdentity> fetchCorporateIdentity(String isin) {
        String validatedIsin = validRegex(isin, ISIN, "isin");

        log.debug(
            "fetching id mapping for {}",
            validatedIsin
        );

        EodhdIdMapping corporateId = fetch(
            uriBuilder -> buildIdMappingUri(validatedIsin, uriBuilder),
            new ParameterizedTypeReference<>() {},
            "Failed to fetch corporate identity for ISIN " + validatedIsin
        );

        if (corporateId == null)
            throw new EodhdClientException("EODHD returned a null id mapping for " + validatedIsin);

        return EodhdResponseMapper.toCorporateIdentity(corporateId);
    }

    private <T> T fetch(
        Function<UriBuilder, URI> uri,
        ParameterizedTypeReference<T> responseType,
        String failureContext
    ) {
        try {
            return restClient.get().uri(uri).retrieve().body(responseType);
        } catch (RuntimeException failure) {
            throw EodhdClientException.forRequest(failureContext, failure);
        }
    }

    private URI buildIdMappingUri(String isin, UriBuilder uriBuilder) {
        var builder = uriBuilder
            .path(ID_MAPPING_PATH)
            .queryParam("filter[isin]", isin);

        if (StringUtils.isNotBlank(token))
            builder.queryParam("api_token", token);

        return builder.build();
    }

}
