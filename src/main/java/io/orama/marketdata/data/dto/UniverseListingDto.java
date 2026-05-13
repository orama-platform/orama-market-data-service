package io.orama.marketdata.data.dto;

public record UniverseListingDto(
    String ticker,
    String isin,
    String exchange,
    String currency
){}
