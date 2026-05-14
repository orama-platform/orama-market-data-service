package io.orama.marketdata.securitymaster.refresh.financials;

public class StaleCorporateFinancialsClaimException extends RuntimeException {
    public StaleCorporateFinancialsClaimException(CorporateFinancialsClaim claim) {
        super("Corporate financials claim is no longer valid: task=%d, version=%d".formatted(
            claim.taskId(),
            claim.claimVersion()
        ));
    }
}
