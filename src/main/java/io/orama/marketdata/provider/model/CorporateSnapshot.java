package io.orama.marketdata.provider.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record CorporateSnapshot(
    Instant timestamp,
    Profile profile,
    Listing listing,
    Quote quote,
    Dividend dividend,
    Valuation valuation
){
    public record Profile(
        String name,
        String country,
        String industry,
        String sector
    ){}

    public record Listing(
        String currency,
        String exchange
    ){}

    public record Quote(
        BigDecimal price,
        BigDecimal dayLow,
        BigDecimal dayHigh,
        BigDecimal yearLow,
        BigDecimal yearHigh,
        BigDecimal changePercent,
        Long volume,
        Instant asOf
    ){}

    public record Dividend(
        BigDecimal rate,
        BigDecimal dividendYield,
        LocalDate exDate,
        BigDecimal payoutRatio,
        BigDecimal fiveYearAvgYield
    ){}

    public record Valuation(
        BigDecimal trailingPE,
        BigDecimal enterpriseValue,
        Long sharesOutstanding,
        BigDecimal trailingEPS,
        BigDecimal marketCap
    ){}
}
