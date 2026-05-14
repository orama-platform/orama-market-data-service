package io.orama.marketdata.universe;

public record MarketClaim(
    Long taskId,
    Long marketId,
    String marketCode,
    long claimVersion
) {
}
