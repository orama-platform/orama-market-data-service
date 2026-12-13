package io.orama.marketdata.provider.yahoo.quotesummary;

import java.math.BigDecimal;

public record SummaryDetail(
    YahooValue<BigDecimal> dayLow,
    YahooValue<BigDecimal> dayHigh,
    YahooValue<BigDecimal> dividendRate,
    YahooValue<Double> dividendYield,
    YahooValue<Long> exDividendDate,
    YahooValue<Double> payoutRatio,
    YahooValue<BigDecimal> fiveYearAvgDividendYield,
    YahooValue<BigDecimal> trailingPE,
    YahooValue<Long> volume,
    YahooValue<BigDecimal> fiftyTwoWeekLow,
    YahooValue<BigDecimal> fiftyTwoWeekHigh
) {
}
