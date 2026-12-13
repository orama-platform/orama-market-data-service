package io.orama.marketdata.provider.yahoo;

import io.orama.marketdata.provider.CorporateSnapshotProvider;
import io.orama.marketdata.provider.DividendProvider;
import io.orama.marketdata.provider.FinancialStatementProvider;
import io.orama.marketdata.provider.model.CorporateSnapshot;
import io.orama.marketdata.provider.model.DividendDistribution;
import io.orama.marketdata.provider.model.FinancialStatement;
import io.orama.marketdata.provider.yahoo.quotesummary.YahooQuoteSummaryResponse;
import io.orama.marketdata.provider.yahoo.timeseries.YahooTimeseriesResponse;
import io.orama.marketdata.reference.Exchange;
import io.orama.marketdata.reference.ExchangeIdentifierRepository;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

import static io.orama.marketdata.provider.yahoo.YahooUtils.quoteSummaryUri;
import static io.orama.marketdata.provider.yahoo.YahooUtils.timeseriesUri;

@Component
public class YahooClient implements CorporateSnapshotProvider, FinancialStatementProvider, DividendProvider {

    private static final String YAHOO_CODE = "YAHOO";

    private final ExchangeIdentifierRepository identifierRepository;
    private final YahooSessionManager sessionManager;
    private final RestClient restClient;
    private final SecurityMasterProperties securityMasterProperties;
    private final YahooEndpoints endpoints;

    public YahooClient(
        @Qualifier("yahooRestClient") RestClient restClient,
        YahooSessionManager sessionManager,
        ExchangeIdentifierRepository identifierRepository,
        SecurityMasterProperties securityMasterProperties,
        YahooEndpoints endpoints
    ) {
        this.restClient = restClient;
        this.sessionManager = sessionManager;
        this.identifierRepository = identifierRepository;
        this.securityMasterProperties = securityMasterProperties;
        this.endpoints = endpoints;
    }

    @Override
    public CorporateSnapshot fetchSnapshot(String ticker, Exchange exchange) {
        String yahooTicker = buildYahooTicker(ticker, exchange);
        var quoteSummary = sessionManager.withRetry(
            session -> getQuoteSummary(yahooTicker, session)
        );
        var exchangeCodes = identifierRepository.findProviderCodesByProviderAndExchange(YAHOO_CODE, exchange);
        return YahooResponseMapper.toSnapshot(yahooTicker, exchangeCodes, quoteSummary);
    }

    @Override
    public List<DividendDistribution> fetchDividends(String ticker, Exchange exchange) {
        String yahooTicker = buildYahooTicker(ticker, exchange);
        var uri = UriComponentsBuilder.fromUri(endpoints.financeOrigin().resolve("/"))
            .pathSegment("v8", "finance", "chart", "{ticker}")
            .queryParam("range", "5y")
            .queryParam("interval", "1d")
            .queryParam("events", "div")
            .queryParam("includeAdjustedClose", false)
            .encode()
            .buildAndExpand(yahooTicker)
            .toUri();

        // The chart endpoint supports unauthenticated requests.
        var body = restClient.get().uri(uri).retrieve().body(String.class);
        var exchangeCodes = identifierRepository.findProviderCodesByProviderAndExchange(YAHOO_CODE, exchange);
        return YahooDividendMapper.map(yahooTicker, exchangeCodes, body);
    }

    private String buildYahooTicker(String ticker, Exchange exchange) {
        return identifierRepository.findSuffixByProviderAndExchange(YAHOO_CODE, exchange)
            .map(String::strip)
            .map(suffix -> suffix.isBlank() ? ticker : ticker + suffix)
            .orElseThrow(() -> new YahooException(
                "Unable to build Yahoo ticker for exchange " + exchange.getName()
            ));
    }

    private YahooQuoteSummaryResponse getQuoteSummary(String ticker, YahooSession session) {
        URI uri = quoteSummaryUri(endpoints.quoteOrigin(), ticker, session.crumb());

        return restClient.get()
            .uri(uri)
            .header(HttpHeaders.COOKIE, session.cookie())
            .retrieve()
            .body(YahooQuoteSummaryResponse.class);
    }

    @Override
    public List<FinancialStatement> fetchStatements(String ticker, Exchange exchange) {
        String yahooTicker = buildYahooTicker(ticker, exchange);
        var financials = sessionManager.withRetry(
            session -> getFinancials(yahooTicker, session)
        );

        return YahooResponseMapper.toFinancials(yahooTicker, financials);
    }

    private YahooTimeseriesResponse getFinancials(String ticker, YahooSession session) {
        URI uri = timeseriesUri(endpoints.financeOrigin(), ticker, session.crumb(), securityMasterProperties.timeframeInYears());

        return restClient.get()
            .uri(uri)
            .header(HttpHeaders.COOKIE, session.cookie())
            .retrieve()
            .body(YahooTimeseriesResponse.class);
    }

}
