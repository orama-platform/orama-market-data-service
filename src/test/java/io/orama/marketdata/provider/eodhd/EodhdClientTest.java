package io.orama.marketdata.provider.eodhd;

import io.orama.marketdata.provider.model.CorporateIdentity;
import io.orama.marketdata.provider.model.ProviderListing;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(OutputCaptureExtension.class)
class EodhdClientTest {

    private static final String TOKEN = "dummy-eodhd-token";
    private static final String ISIN = "US0000000010";

    @ParameterizedTest
    @CsvSource({
        "BAD_REQUEST, invalid",
        "INTERNAL_SERVER_ERROR, invalid",
        "PAYMENT_REQUIRED, 10800",
        "TOO_MANY_REQUESTS, 'Thu, 1 Jan 2026 23:00:00 GMT'"
    })
    void retainsOnlySafeHttpDiagnostics(HttpStatus status, String retryAfter, CapturedOutput output) {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new EodhdClient(builder, "https://eodhd.test", TOKEN);
        expectUsListings(server).andExpect(queryParam("api_token", TOKEN))
            .andRespond(request -> withStatus(status)
                .header(HttpHeaders.LOCATION, request.getURI().toString())
                .header(HttpHeaders.RETRY_AFTER, retryAfter.equals("invalid") ? TOKEN : retryAfter)
                .body(request.getURI().toString())
                .createResponse(request));

        var failure = catchThrowableOfType(EodhdClientException.class, () -> client.fetchListings("US"));
        assertThat(failure).hasMessageContaining("market code US").hasMessageContaining("HTTP " + status.value());
        assertThat(failure.getCause()).isInstanceOfSatisfying(RestClientResponseException.class, http -> {
            assertThat(http.getStatusCode()).isEqualTo(status);
            assertThat(http.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER))
                .isEqualTo(retryAfter.equals("invalid") ? null : retryAfter);
            assertThat(http.getResponseHeaders().getFirst(HttpHeaders.LOCATION)).isNull();
            assertThat(http.getResponseBodyAsByteArray()).isEmpty();
        });
        assertSafeToLog(failure, output);
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"listings, ConnectException", "delistings, SocketTimeoutException", "identity, SocketTimeoutException"})
    void removesUrisFromTransportFailureChains(String endpoint, String reason, CapturedOutput output) {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new EodhdClient(builder, "https://eodhd.test", TOKEN);
        var expectation = endpoint.equals("identity")
            ? server.expect(requestTo(startsWith("https://eodhd.test/api/id-mapping?filter%5Bisin%5D=" + ISIN + "&")))
            : expectUsListings(server);
        expectation.andExpect(queryParam("api_token", TOKEN)).andRespond(request -> {
            var uri = request.getURI().toString();
            IOException cause = reason.equals("ConnectException")
                ? new ConnectException(uri) : new SocketTimeoutException(uri);
            cause.addSuppressed(new IOException(uri));
            throw new IOException(uri, cause);
        });

        var failure = catchThrowableOfType(EodhdClientException.class, () -> {
            switch (endpoint) {
                case "listings" -> client.fetchListings("US");
                case "delistings" -> client.fetchDelistedListings("US");
                case "identity" -> client.fetchCorporateIdentity(ISIN);
                default -> throw new AssertionError(endpoint);
            }
        });
        assertThat(failure)
            .hasMessageContaining(endpoint.equals("identity") ? ISIN : "market code US")
            .hasMessageContaining(reason);
        assertSafeToLog(failure, output);
        server.verify();
    }

    private static void assertSafeToLog(EodhdClientException failure, CapturedOutput output) {
        assertThat(failure).hasStackTraceContaining("EodhdClientException");
        assertThat(ExceptionUtils.getStackTrace(failure))
            .doesNotContain(TOKEN, "api_token=");
        LoggerFactory.getLogger(EodhdClientTest.class).warn("EODHD ingestion failed", failure);
        assertThat(output.getAll()).contains("EODHD ingestion failed", failure.getMessage())
            .doesNotContain(TOKEN, "api_token=");
    }

    @Test
    void readsExplicitDelistingsSeparatelyFromActiveListings() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var eodhd = new EodhdClient(builder, "https://eodhd.test", "");
        expectUsListings(server).andExpect(queryParam("delisted", "1"))
            .andRespond(withSuccess("""
                [{ "Code": "OLD", "Currency": "USD", "Isin": "US0000000010", "Exchange": "NYSE" }]
                """, APPLICATION_JSON));

        assertThat(eodhd.fetchDelistedListings("US"))
            .containsExactly(new ProviderListing("OLD", "US0000000010", "NYSE", "USD"));
        server.verify();
    }

    @Test
    void rejectsEntireMarketResponseWhenOneListingIsNull() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var eodhd = new EodhdClient(builder, "https://eodhd.test", "");
        expectUsListings(server)
            .andRespond(withSuccess("""
                [
                  { "Code": "TEST", "Currency": "USD", "Isin": "US0000000010", "Exchange": "NYSE" },
                  null
                ]
                """, APPLICATION_JSON));

        assertThatExceptionOfType(EodhdClientException.class)
            .isThrownBy(() -> eodhd.fetchListings("US"))
            .withMessageContaining("null listing for market code US");
        server.verify();
    }

    @Test
    void malformedListingResponseReportsMarketAndDecodingFailureType(CapturedOutput output) {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var eodhd = new EodhdClient(builder, "https://eodhd.test", TOKEN);
        expectUsListings(server).andRespond(withSuccess("[ " + TOKEN, APPLICATION_JSON));

        var failure = catchThrowableOfType(EodhdClientException.class, () -> eodhd.fetchListings("US"));
        assertThat(failure)
            .hasMessageContaining("Failed to fetch listings for market code US")
            .hasMessageContaining("HttpMessageNotReadableException")
            .hasMessageContaining("StreamReadException")
            .hasNoCause();
        assertSafeToLog(failure, output);
        server.verify();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        { "cik": "0000000001" } | | 0000000001
        { "lei": "00000000000000000098" } | 00000000000000000098 |
        """)
    void acceptsAnIdentityWithOnlyOneIdentifier(String mapping, String lei, String cik) {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var eodhd = new EodhdClient(builder, "https://eodhd.test", "");
        var isin = "US0000000010";
        expectIdMapping(server, isin)
            .andRespond(withSuccess("{ \"data\": [%s] }".formatted(mapping), APPLICATION_JSON));

        assertThat(eodhd.fetchCorporateIdentity(isin)).contains(new CorporateIdentity(lei, cik));
        server.verify();
    }

    @Test
    void rejectsConflictingCiksForTheSameIsin() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var eodhd = new EodhdClient(builder, "https://eodhd.test", "");
        var isin = "US0000000010";
        expectIdMapping(server, isin)
            .andRespond(withSuccess("""
                {
                  "data": [
                    { "lei": "00000000000000000098", "cik": "0000000001" },
                    { "lei": "00000000000000000098", "cik": "0000000002" }
                  ]
                }
                """, APPLICATION_JSON));

        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> eodhd.fetchCorporateIdentity(isin))
            .withMessageContaining("Conflicting corporate identifiers");
        server.verify();
    }

    private static ResponseActions expectIdMapping(MockRestServiceServer server, String isin) {
        return server.expect(requestTo("https://eodhd.test/api/id-mapping?filter%5Bisin%5D=" + isin))
            .andExpect(method(GET));
    }

    private static ResponseActions expectUsListings(MockRestServiceServer server) {
        return server.expect(requestTo(startsWith("https://eodhd.test/api/exchange-symbol-list/US?")))
            .andExpect(method(GET))
            .andExpect(queryParam("fmt", "json"))
            .andExpect(queryParam("type", "stock"));
    }
}
