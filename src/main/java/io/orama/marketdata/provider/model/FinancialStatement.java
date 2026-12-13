package io.orama.marketdata.provider.model;

import io.orama.marketdata.common.FinancialPeriodType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FinancialStatement(
    Period period,
    String currency,
    IncomeSt income,
    BalanceSheetSt balanceSheet,
    CashFlowSt cashFlow
){
    public String cure() {
        return null;
    }

    public record Period(
        LocalDate date,
        FinancialPeriodType type
    ){}

    public record IncomeSt(
        BigDecimal totalRevenue,
        BigDecimal costOfRevenue,
        BigDecimal grossProfit,
        BigDecimal operatingExpense,
        BigDecimal ebit,
        BigDecimal ebitda,
        BigDecimal pretaxIncome,
        BigDecimal interestIncome,
        BigDecimal interestExpense,
        BigDecimal taxProvision,
        BigDecimal netIncome,
        BigDecimal dilutedEPS
    ){}

    public record BalanceSheetSt(
        BigDecimal currentAssets,
        BigDecimal totalAssets,
        BigDecimal currentLiabilities,
        BigDecimal totalLiabilities,
        BigDecimal cashAndEquivalents,
        BigDecimal inventory,
        BigDecimal accountsReceivable,
        BigDecimal accountsPayable,
        BigDecimal currentDebt,
        BigDecimal longTermDebt,
        BigDecimal netDebt,
        BigDecimal totalDebt,
        BigDecimal stockHoldersEquity
    ){}

    public record CashFlowSt(
        BigDecimal stockIssuance,
        BigDecimal dividendsPaid,
        BigDecimal operatingCashFlow,
        BigDecimal capex,
        BigDecimal freeCashFlow
    ){}
}
