package io.orama.marketdata.data.yahoo;

import io.orama.marketdata.data.DividendProvider;
import io.orama.marketdata.data.FinancialStatementProvider;
import io.orama.marketdata.data.MarketDataProvider;
import io.orama.marketdata.data.dto.CorporateSnapshot;
import io.orama.marketdata.data.dto.DividendDistribution;
import io.orama.marketdata.data.dto.FinancialStatement;
import io.orama.marketdata.data.yahoo.dto.quote.YahooQuoteSummaryResponse;
import io.orama.marketdata.data.yahoo.dto.timeseries.YahooTimeseriesResponse;
import io.orama.marketdata.exchange.Exchange;
import io.orama.marketdata.exchange.ExchangeIdentifierRepository;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

import static io.orama.marketdata.data.yahoo.YahooUtils.quoteSummaryUri;
import static io.orama.marketdata.data.yahoo.YahooUtils.timeseriesUri;

@Component
public class YahooClient implements MarketDataProvider, FinancialStatementProvider, DividendProvider {

    private static final String YAHOO_CODE = "YAHOO";

    private final ExchangeIdentifierRepository identifierRepository;
    private final SessionManager sessionManager;
    private final RestClient restClient;
    private final SecurityMasterProperties securityMasterProperties;
    private final YahooEndpoints endpoints;

    public YahooClient(
        @Qualifier("yahooRestClient") RestClient restClient,
        SessionManager sessionManager,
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
        return YahooMapper.toSnapshot(yahooTicker, exchangeCodes, quoteSummary);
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

        return YahooMapper.toFinancials(yahooTicker, financials);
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
