package io.orama.marketdata.provider.yahoo;

import io.orama.marketdata.reference.Exchange;
import io.orama.marketdata.reference.ExchangeIdentifierRepository;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.TEXT_PLAIN;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;

class YahooClientTest {

    private static final String QUOTE_RESPONSE = """
        {
          "quoteSummary": {
            "result": [{ "price": {
              "shortName": "Test Issuer",
              "symbol": "TEST.L",
              "currency": "GBP",
              "exchange": "LSE",
              "exchangeName": "LSE",
              "regularMarketPrice": { "raw": 125.50 },
              "regularMarketTime": 1767366000
            } }],
            "error": null
          }
        }
        """;

    @Test
    void retrievesUnaggregatedDividendEventsWithExchangeLocalDatesAndReportedUnits() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);
        server.expect(requestTo(startsWith("https://query1.finance.yahoo.com/v8/finance/chart/TEST.L?")))
            .andExpect(method(GET))
            .andExpect(queryParam("range", "5y"))
            .andExpect(queryParam("interval", "1d"))
            .andExpect(queryParam("events", "div"))
            .andRespond(withSuccess("""
                {"chart":{"error":null,"result":[{
                    "meta":{"symbol":"TEST.L","exchangeName":"LSE",
                            "exchangeTimezoneName":"Europe/London","currency":"GBp"},
                    "timestamp":[1786577400],
                    "events":{"dividends":{
                        "first":{"date":1786577400,"amount":27.869999},
                        "second":{"date":1794470400,"amount":0.31,"currency":"USD"}
                    }}
                }]}}
                """, APPLICATION_JSON));

        var distributions = yahoo.fetchDividends("TEST", exchange);

        assertThat(distributions).hasSize(2);
        assertThat(distributions.getFirst().exDate()).isEqualTo(LocalDate.parse("2026-08-13"));
        assertThat(distributions.getFirst().amountPerShare()).isEqualByComparingTo("27.869999");
        assertThat(distributions.getFirst().currency()).isEqualTo("GBX");
        assertThat(distributions.getLast().currency()).isEqualTo("USD");
        server.verify();
    }

    @Test
    void retriesUnauthorizedQuoteRequestWithFreshCookieAndCrumb() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);

        expectQuoteWithNewSession(server, "A1=old-session", "old-crumb")
            .andRespond(withUnauthorizedRequest());
        expectQuoteWithNewSession(server, "A1=new-session", "new-crumb")
            .andRespond(withSuccess(QUOTE_RESPONSE, APPLICATION_JSON));

        var snapshot = yahoo.fetchSnapshot("TEST", exchange);

        server.verify();
        assertThat(snapshot.listing().currency()).isEqualTo("GBP");
        assertThat(snapshot.quote().price()).isEqualByComparingTo("125.50");
        assertThat(snapshot.quote().asOf()).isEqualTo(Instant.parse("2026-01-02T15:00:00Z"));
    }

    @ParameterizedTest
    @CsvSource({"OTHER.L, LSE, symbol", "TEST.L, NYQ, exchange", "'', LSE, symbol", "TEST.L, '', exchange"})
    void rejectsQuotesWithUnverifiedListingIdentity(String symbol, String exchangeCode, String field) {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);
        var response = QUOTE_RESPONSE.replace("\"symbol\": \"TEST.L\"", "\"symbol\": \"" + symbol + "\"")
            .replace("\"exchange\": \"LSE\"", "\"exchange\": \"" + exchangeCode + "\"");
        expectQuoteWithNewSession(server, "A1=test-session", "test-crumb")
            .andRespond(withSuccess(response, APPLICATION_JSON));

        assertThatThrownBy(() -> yahoo.fetchSnapshot("TEST", exchange))
            .isInstanceOf(YahooException.class)
            .hasMessageContaining(field, "TEST.L");
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"GBp, GBX", "ZAc, ZAC"})
    void identifiesMinorQuoteUnitsWithoutChangingAmounts(String providerCurrency, String expectedUnit) {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);
        expectQuoteWithNewSession(server, "A1=test-session", "test-crumb")
            .andRespond(withSuccess(QUOTE_RESPONSE.replace("\"GBP\"", "\"" + providerCurrency + "\""), APPLICATION_JSON));

        var snapshot = yahoo.fetchSnapshot("TEST", exchange);

        assertThat(snapshot.listing().currency()).isEqualTo(expectedUnit);
        assertThat(snapshot.quote().price()).isEqualByComparingTo("125.50");
        server.verify();
    }

    @Test
    void mapsFinancialStatementsForMatchingExchangeQualifiedTicker() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);

        expectNewSession(server, "A1=test-session", "test-crumb");
        server.expect(requestTo(startsWith(
                "https://query1.finance.yahoo.com/ws/fundamentals-timeseries/v1/finance/timeseries/VOD.L?")))
            .andExpect(method(GET))
            .andExpect(queryParam("crumb", "test-crumb"))
            .andExpect(header(HttpHeaders.COOKIE, "A1=test-session"))
            .andRespond(withSuccess("""
                {
                  "timeseries": {
                    "result": [{
                      "meta": { "symbol": ["VOD.L"], "type": ["annualTotalRevenue"] },
                      "annualTotalRevenue": [
                        { "asOfDate": "2025-03-31", "periodType": "12M", "currencyCode": "GBP",
                          "reportedValue": { "raw": 500000000 } }
                      ]
                    }],
                    "error": null
                  }
                }
                """, APPLICATION_JSON));

        assertThat(yahoo.fetchStatements("VOD", exchange)).singleElement().satisfies(statement ->
            assertThat(statement.income().totalRevenue()).isEqualByComparingTo("500000000"));
        server.verify();
    }

    @Test
    void stopsAfterSecondUnauthorizedQuoteRequestAndSurfacesItsError() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);

        expectQuoteWithNewSession(server, "A1=old-session", "old-crumb")
            .andRespond(withUnauthorizedRequest().body("Original session rejected").contentType(TEXT_PLAIN));
        expectQuoteWithNewSession(server, "A1=new-session", "new-crumb")
            .andRespond(withUnauthorizedRequest().body("Replacement session rejected").contentType(TEXT_PLAIN));

        assertThatThrownBy(() -> yahoo.fetchSnapshot("TEST", exchange))
            .isInstanceOfSatisfying(HttpClientErrorException.Unauthorized.class, failure ->
                assertThat(failure.getResponseBodyAsString()).isEqualTo("Replacement session rejected")
            );
        server.verify();
    }

    @Test
    void surfacesRateLimitWhileGettingTheSessionCookie() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);
        server.expect(requestTo("https://fc.yahoo.com"))
            .andExpect(method(GET))
            .andRespond(withTooManyRequests(120));

        assertThatThrownBy(() -> yahoo.fetchSnapshot("TEST", exchange))
            .isInstanceOfSatisfying(HttpClientErrorException.TooManyRequests.class, failure ->
                assertThat(failure.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("120"));
        server.verify();
    }

    @Test
    void surfacesRateLimitWithoutRetryingOrDiscardingSession() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var exchange = mock(Exchange.class);
        var yahoo = yahooClient(builder.build(), exchange);

        expectQuoteWithNewSession(server, "A1=test-session", "test-crumb")
            .andRespond(withTooManyRequests(60).body("Rate limit reached").contentType(TEXT_PLAIN));
        expectQuote(server, "A1=test-session", "test-crumb")
            .andRespond(withSuccess(QUOTE_RESPONSE, APPLICATION_JSON));

        assertThatThrownBy(() -> yahoo.fetchSnapshot("TEST", exchange))
            .isInstanceOfSatisfying(HttpClientErrorException.TooManyRequests.class, failure -> {
                var responseHeaders = failure.getResponseHeaders();
                assertThat(responseHeaders).isNotNull();
                assertThat(responseHeaders.getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
                assertThat(failure.getResponseBodyAsString()).isEqualTo("Rate limit reached");
            });

        assertThat(yahoo.fetchSnapshot("TEST", exchange).quote().price()).isEqualByComparingTo("125.50");
        server.verify();
    }

    private static YahooClient yahooClient(RestClient restClient, Exchange exchange) {
        var identifiers = mock(ExchangeIdentifierRepository.class);
        when(identifiers.findSuffixByProviderAndExchange("YAHOO", exchange)).thenReturn(Optional.of(".L"));
        when(identifiers.findProviderCodesByProviderAndExchange("YAHOO", exchange)).thenReturn(List.of("LSE"));
        var endpoints = new YahooEndpoints(URI.create("https://fc.yahoo.com"),
            URI.create("https://query1.finance.yahoo.com"), URI.create("https://query2.finance.yahoo.com"));
        return new YahooClient(
            restClient, new YahooSessionManager(restClient, endpoints), identifiers, mock(SecurityMasterProperties.class), endpoints
        );
    }

    private static ResponseActions expectQuoteWithNewSession(MockRestServiceServer server, String cookie, String crumb) {
        expectNewSession(server, cookie, crumb);
        return expectQuote(server, cookie, crumb);
    }

    private static void expectNewSession(MockRestServiceServer server, String cookie, String crumb) {
        server.expect(requestTo("https://fc.yahoo.com"))
            .andExpect(method(GET))
            .andRespond(withSuccess().header(HttpHeaders.SET_COOKIE, cookie + "; Path=/; Secure; HttpOnly"));
        server.expect(requestTo("https://query1.finance.yahoo.com/v1/test/getcrumb"))
            .andExpect(method(GET))
            .andExpect(header(HttpHeaders.COOKIE, cookie))
            .andRespond(withSuccess(crumb, TEXT_PLAIN));
    }

    private static ResponseActions expectQuote(MockRestServiceServer server, String cookie, String crumb) {
        return server.expect(requestTo(startsWith("https://query2.finance.yahoo.com/v10/finance/quoteSummary/TEST.L?")))
            .andExpect(method(GET))
            .andExpect(queryParam("crumb", crumb))
            .andExpect(header(HttpHeaders.COOKIE, cookie));
    }
}
