package io.orama.marketdata.securitymaster.refresh.financials;

public record CorporateFinancialsClaim(
    Long taskId,
    Long corporateId,
    long claimVersion
) {}
