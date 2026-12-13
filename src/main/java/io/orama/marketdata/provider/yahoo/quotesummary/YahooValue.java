package io.orama.marketdata.provider.yahoo.quotesummary;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record YahooValue<T>(
    T raw,
    String fmt,
    String longFmt
){}
