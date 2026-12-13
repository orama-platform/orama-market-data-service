package io.orama.marketdata.provider.yahoo.quotesummary;

import java.math.BigDecimal;

public record DefaultKeyStatistics(
    YahooValue<BigDecimal> enterpriseValue,
    YahooValue<Long> sharesOutstanding,
    YahooValue<Double> trailingEps
){}
