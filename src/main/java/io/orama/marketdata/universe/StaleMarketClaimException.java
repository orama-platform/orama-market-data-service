package io.orama.marketdata.universe;

public class StaleMarketClaimException extends RuntimeException {
    private static final String MESSAGE = "Market claim is expired or superseded: %d, version: %d";

    public StaleMarketClaimException(MarketClaim claim) {
        super(MESSAGE.formatted(claim.marketId(), claim.claimVersion()));
    }
}
