package io.orama.marketdata.provider.yahoo.quotesummary;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record YahooQuoteSummaryResponse(QuoteSummary quoteSummary) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuoteSummary(
        List<Result> result,
        Object error
    ){}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(
        SummaryDetail summaryDetail,
        SummaryProfile summaryProfile,
        PriceModule price,
        DefaultKeyStatistics defaultKeyStatistics
    ){}
}
