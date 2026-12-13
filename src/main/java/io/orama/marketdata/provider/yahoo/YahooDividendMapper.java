package io.orama.marketdata.provider.yahoo;

import io.orama.marketdata.provider.model.DividendDistribution;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.List;

@Slf4j
final class YahooDividendMapper {

    private static final long MAX_EVENT_EPOCH = Instant.parse("9999-12-30T00:00:00Z").getEpochSecond();

    private static final JsonMapper JSON = JsonMapper.builder()
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .build();

    private YahooDividendMapper() {}

    static List<DividendDistribution> map(String ticker, Collection<String> exchangeCodes, String body) {
        if (body == null)
            throw invalid(ticker, "missing chart response");

        JsonNode chart;
        try {
            chart = JSON.readTree(body).path("chart");
        } catch (JacksonException e) {
            throw new YahooException("Malformed Yahoo dividend chart for " + ticker, e);
        }
        if (chart.hasNonNull("error"))
            throw invalid(ticker, "chart returned an error");

        var results = chart.path("result");
        if (!results.isArray() || results.size() != 1)
            throw invalid(ticker, "expected a single chart result");

        var result = results.path(0);
        var metadata = result.path("meta");
        if (!ticker.equals(metadata.path("symbol").asString("")) ||
            !exchangeCodes.contains(metadata.path("exchangeName").asString("")))
            throw invalid(ticker, "chart symbol or exchange did not match the requested listing");

        var timestamps = result.path("timestamp");
        if (!timestamps.isArray() || timestamps.isEmpty())
            throw invalid(ticker, "missing chart timestamps");

        // A valid chart omits events when Yahoo has no distributions for the range.
        var events = result.path("events");
        if (events.isMissingNode())
            return List.of();
        var dividends = events.path("dividends");
        if (!events.isObject() || (!dividends.isMissingNode() && !dividends.isObject()))
            throw invalid(ticker, "malformed event collection");
        if (dividends.isEmpty())
            return List.of();

        ZoneId zone;
        try {
            zone = ZoneId.of(metadata.path("exchangeTimezoneName").asString(""));
        } catch (DateTimeException e) {
            throw new YahooException("Invalid exchange time zone for " + ticker, e);
        }

        var chartCurrency = metadata.path("currency").asString("");
        var valid = new ArrayList<DividendDistribution>();
        int eventNumber = 0;
        for (var event : dividends) {
            eventNumber++;
            mapEvent(ticker, eventNumber, event, zone, chartCurrency).ifPresent(valid::add);
        }
        return List.copyOf(valid);
    }

    private static Optional<DividendDistribution> mapEvent(
        String ticker, int eventNumber, JsonNode event, ZoneId zone, String chartCurrency
    ) {
        var date = event.path("date");
        var amount = event.path("amount");
        if (!date.isIntegralNumber() || !date.canConvertToLong() || date.asLong() <= 0 ||
            date.asLong() > MAX_EVENT_EPOCH || !amount.isNumber() || amount.decimalValue().signum() <= 0)
            return skip(ticker, eventNumber, "invalid event date or amount");

        var currencyNode = event.path("currency");
        if (!currencyNode.isMissingNode() && !currencyNode.isString())
            return skip(ticker, eventNumber, "invalid event currency");

        var eventCurrency = currencyNode.asString("");
        var unit = YahooUtils.currencyCode(eventCurrency.isEmpty() ? chartCurrency : eventCurrency);
        if (!unit.matches("[A-Z]{3}"))
            return skip(ticker, eventNumber, "missing or invalid dividend currency");

        return Optional.of(new DividendDistribution(
            Instant.ofEpochSecond(date.asLong()).atZone(zone).toLocalDate(),
            amount.decimalValue(),
            unit
        ));
    }

    private static Optional<DividendDistribution> skip(String ticker, int eventNumber, String reason) {
        log.warn("Skipping Yahoo dividend event {} for {}: {}", eventNumber, ticker, reason);
        return Optional.empty();
    }

    private static YahooException invalid(String ticker, String reason) {
        return new YahooException("Invalid Yahoo dividend chart for %s: %s".formatted(ticker, reason));
    }
}
