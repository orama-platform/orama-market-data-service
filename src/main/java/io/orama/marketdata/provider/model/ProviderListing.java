package io.orama.marketdata.provider.model;

public record ProviderListing(
    String ticker,
    String isin,
    String exchange,
    String currency
){}
