package io.orama.marketdata.universe;

import io.orama.marketdata.common.task.LeaseHeartbeat;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

@Component
public class UniverseLeaseHeartbeat {

    private final MarketClaimRepository claimRepository;
    private final UniverseProperties props;
    private final LeaseHeartbeat heartbeat;

    public UniverseLeaseHeartbeat(
        MarketClaimRepository claimRepository,
        UniverseProperties props
    ) {
        this.claimRepository = claimRepository;
        this.props = props;
        this.heartbeat = new LeaseHeartbeat(
            props.batchSize(),
            "universe-heartbeat-",
            props.heartbeatInterval(),
            props.maxFetchDuration()
        );
    }

    public LeaseHeartbeat.Handle start(MarketClaim claim) {
        String description = "Universe market %s, claim version %d".formatted(
            claim.marketCode(),
            claim.claimVersion()
        );

        return heartbeat.start(
            description,
            () -> {
                if (!claimRepository.renew(claim, props.leaseDuration()))
                    throw new StaleMarketClaimException(claim);
            }
        );
    }

    @PreDestroy
    public void close() {
        heartbeat.close();
    }

}
