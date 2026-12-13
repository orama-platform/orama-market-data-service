package io.orama.marketdata.securitymaster.refresh.snapshot;

public record CorporateSnapshotTaskKey(
    Long exchangeId,
    String ticker
){}
