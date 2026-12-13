package io.orama.marketdata.provider.eodhd;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EodhdListing(
    @JsonProperty("Code") String code,
    @JsonProperty("Currency") String currency,
    @JsonProperty("Isin") String isin,
    @JsonProperty("Exchange") String exchange
) {}
