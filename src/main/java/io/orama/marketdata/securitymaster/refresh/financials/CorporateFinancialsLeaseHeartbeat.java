package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.common.concurrent.LeaseHeartBeat;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class CorporateFinancialsLeaseHeartbeat {

    private final CorporateFinancialsTaskRepository taskRepository;
    private final Duration leaseDuration;
    private final LeaseHeartBeat heartbeat;

    public CorporateFinancialsLeaseHeartbeat(
        CorporateFinancialsTaskRepository taskRepository,
        SecurityMasterProperties props) {

        this.taskRepository = taskRepository;
        var settings = props.statement();
        this.leaseDuration = settings.leaseDuration();

        this.heartbeat = new LeaseHeartBeat(
            props.parallel(),
            "corporate-financials-heartbeat-",
            settings.heartbeatInterval(),
            settings.maxFetchDuration()
        );
    }

    public LeaseHeartBeat.Handle start(CorporateFinancialsClaim claim) {
        return heartbeat.start(
            "corporate financials task " + claim.taskId(),
            () -> {
                boolean renewed = taskRepository.renew(claim, leaseDuration);

                if (!renewed)
                    throw new StaleCorporateFinancialsClaimException(claim);
            }
        );
    }

    @PreDestroy
    public void close() {
        heartbeat.close();
    }

}
