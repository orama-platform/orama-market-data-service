package io.orama.marketdata.universe;

import io.orama.marketdata.common.concurrent.LeaseHeartBeat;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

@Component
public class UniverseLeaseHeartbeat {

    private final UniverseClaimRepository claimRepository;
    private final UniverseProperties props;
    private final LeaseHeartBeat heartbeat;

    public UniverseLeaseHeartbeat(
        UniverseClaimRepository claimRepository,
        UniverseProperties props
    ) {
        this.claimRepository = claimRepository;
        this.props = props;
        this.heartbeat = new LeaseHeartBeat(
            props.batchSize(),
            "universe-heartbeat-",
            props.heartbeatInterval(),
            props.maxFetchDuration()
        );
    }

    public LeaseHeartBeat.Handle start(MarketClaim claim) {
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
