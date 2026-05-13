package io.orama.marketdata.securitymaster.refresh.snapshot;

import io.orama.marketdata.common.concurrent.LeaseHeartBeat;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

@Component
public class CorporateSnapshotLeaseHeartbeat {

    private final CorporateSnapshotTaskRepository taskRepository;
    private final SecurityMasterProperties props;
    private final LeaseHeartBeat heartbeat;

    public CorporateSnapshotLeaseHeartbeat(
        CorporateSnapshotTaskRepository taskRepository,
        SecurityMasterProperties props) {

        this.taskRepository = taskRepository;
        this.props = props;

        var settings = props.snapshot();

        this.heartbeat = new LeaseHeartBeat(
            props.parallel(),
            "corporate-snapshot-heartbeat-",
            settings.heartbeatInterval(),
            settings.maxFetchDuration()
        );
    }

    public LeaseHeartBeat.Handle start(CorporateSnapshotClaim claim) {
        return heartbeat.start(
            "corporate snapshot task " + claim.taskId(),
            () -> {
                boolean renewed = taskRepository.renew(claim, props.snapshot().leaseDuration());

                if (!renewed)
                    throw new StaleCorporateSnapshotClaimException(claim);
            }
        );
    }

    @PreDestroy
    public void close() {
        heartbeat.close();
    }

}
