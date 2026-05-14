package io.orama.marketdata.securitymaster.refresh.snapshot;

import java.time.Instant;

public record CorporateSnapshotClaim(
    Long taskId,
    String ticker,
    String isin,
    Long exchangeId,
    String currencyCode,
    Instant quoteNotBefore,
    long claimVersion
) {
}
