package io.orama.marketdata.provider.eodhd;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EodhdIdMapping(
    @JsonProperty("data") List<IdMapping> data
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IdMapping(
        String lei,
        String cik
    ){}
}
