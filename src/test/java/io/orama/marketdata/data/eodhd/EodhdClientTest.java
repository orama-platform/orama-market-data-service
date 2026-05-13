package io.orama.marketdata.data.eodhd;

import io.orama.marketdata.data.dto.CorporateIdentityDto;
import io.orama.marketdata.data.dto.UniverseListingDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.exc.StreamReadException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EodhdClientTest {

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
            .containsExactly(new UniverseListingDto("OLD", "US0000000010", "NYSE", "USD"));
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
    void malformedListingResponseReportsMarketAndPreservesDecodingFailure() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var eodhd = new EodhdClient(builder, "https://eodhd.test", "");
        expectUsListings(server).andRespond(withSuccess("""
            [
              { "Code": "TEST", "Currency": "USD", "Isin": "US0000000010", "Exchange": "NYSE" }
            """, APPLICATION_JSON));

        assertThatExceptionOfType(EodhdClientException.class)
            .isThrownBy(() -> eodhd.fetchListings("US"))
            .withMessageContaining("Failed to fetch listings for market code US")
            .withCauseInstanceOf(RestClientException.class)
            .withRootCauseInstanceOf(StreamReadException.class);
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

        assertThat(eodhd.fetchCorporateIdentity(isin)).contains(new CorporateIdentityDto(lei, cik));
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
