package io.orama.marketdata.data.yahoo.dto.quote;

import io.orama.marketdata.data.yahoo.dto.YahooValue;

import java.math.BigDecimal;

public record DefaultKeyStatistics(
    YahooValue<BigDecimal> enterpriseValue,
    YahooValue<Long> sharesOutstanding,
    YahooValue<Double> trailingEps
){}
