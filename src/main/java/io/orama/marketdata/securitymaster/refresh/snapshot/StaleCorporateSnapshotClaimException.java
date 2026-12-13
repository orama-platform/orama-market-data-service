package io.orama.marketdata.securitymaster.refresh.snapshot;

public class StaleCorporateSnapshotClaimException extends RuntimeException {
    public StaleCorporateSnapshotClaimException(CorporateSnapshotClaim claim) {
        super("Corporate snapshot claim is no longer valid: task=%d, version=%d".formatted(
            claim.taskId(),
            claim.claimVersion()
        ));
    }
}
