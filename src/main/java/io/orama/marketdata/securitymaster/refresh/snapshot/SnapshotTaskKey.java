package io.orama.marketdata.securitymaster.refresh.snapshot;

public record SnapshotTaskKey(
    Long exchangeId,
    String ticker
){}
