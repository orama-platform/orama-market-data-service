package io.orama.marketdata.provider.yahoo.quotesummary;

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
