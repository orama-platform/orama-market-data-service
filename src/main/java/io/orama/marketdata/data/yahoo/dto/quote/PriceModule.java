package io.orama.marketdata.data.yahoo.dto.quote;

import io.orama.marketdata.data.yahoo.dto.YahooValue;

import java.math.BigDecimal;

public record PriceModule(
    String symbol,
    String shortName,
    String currency,
    String exchange,
    String exchangeName,
    YahooValue<Double> regularMarketChangePercent,
    YahooValue<BigDecimal> regularMarketPrice,
    Long regularMarketTime
){}
