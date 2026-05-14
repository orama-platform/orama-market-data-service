package io.orama.marketdata.data.yahoo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record YahooValue<T>(
    T raw,
    String fmt,
    String longFmt
){}
