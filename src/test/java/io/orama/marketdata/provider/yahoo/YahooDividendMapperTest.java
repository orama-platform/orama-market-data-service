package io.orama.marketdata.provider.yahoo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YahooDividendMapperTest {

    @Test
    void treatsMissingDividendStreamOnValidChartAsEmpty() {
        assertThat(map(chart(""))).isEmpty();
        assertThat(map(chart(",\"events\":{\"dividends\":{}}"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "{}",
        "{\"chart\":{\"error\":{\"code\":\"Not Found\"},\"result\":null}}",
        "{\"chart\":{\"result\":[{}]}}",
        "{\"chart\":{\"result\":[]}}"
    })
    void rejectsInvalidChart(String body) {
        assertThatThrownBy(() -> map(body)).isInstanceOf(YahooException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "[]", "{\"dividends\":null}", "{\"dividends\":[]}"})
    void rejectsMalformedEventCollections(String events) {
        assertThatThrownBy(() -> map(chart(",\"events\":" + events))).isInstanceOf(YahooException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"amount\":0.25}",
        "{\"date\":1786604400,\"amount\":\"0.25\"}",
        "{\"date\":1786604400,\"amount\":-0.25}",
        "{\"date\":9223372036854775807,\"amount\":0.25}",
        "{\"date\":1786604400,\"amount\":0.25,\"currency\":\"?GB\"}"
    })
    void keepsValidEventsWhenAnotherEventIsMalformed(String invalid) {
        var body = chart("""
            ,"events":{"dividends":{"bad":%s,"good":{"date":1786604400,"amount":0.25}}}
            """.formatted(invalid));
        assertThat(map(body)).hasSize(1);
    }

    @Test
    void skipsEventWithoutReportedCurrencyAndKeepsEventWithExplicitCurrency() {
        var body = chart("""
            ,"events":{"dividends":{
                "missing":{"date":1786604400,"amount":0.1},
                "explicit":{"date":1794470400,"amount":0.2,"currency":"USD"}
            }}
            """).replace("\"currency\":\"GBP\",", "");
        assertThat(map(body)).hasSize(1);
    }

    @Test
    void rejectsOtherListings() {
        assertThatThrownBy(() -> map(chart("").replace("TEST.L", "OTHER.L")))
            .isInstanceOf(YahooException.class).hasMessageContaining("symbol");
        assertThatThrownBy(() -> map(chart("").replace("LSE", "NYQ")))
            .isInstanceOf(YahooException.class).hasMessageContaining("exchange");
    }

    private static String chart(String fields) {
        return """
            {"chart":{"result":[{
                "meta":{"symbol":"TEST.L","exchangeName":"LSE","currency":"GBP","exchangeTimezoneName":"Europe/London"},
                "timestamp":[1786604400]%s
            }],"error":null}}
            """.formatted(fields);
    }

    private static List<?> map(String body) {
        return YahooDividendMapper.map("TEST.L", List.of("LSE"), body);
    }
}
