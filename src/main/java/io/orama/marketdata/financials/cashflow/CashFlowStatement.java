package io.orama.marketdata.financials.cashflow;

import io.orama.marketdata.common.persistence.Auditable;
import io.orama.marketdata.financials.FinancialReport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;

import java.math.BigDecimal;

import static io.orama.marketdata.common.validation.DomainChecks.nonNegative;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "cash_flow_statement",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_cash_flow_statement_financial_report",
        columnNames = "financial_report_id"
    )
)
@Getter
public class CashFlowStatement extends Auditable {

    @OneToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "financial_report_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_cash_flow_statement_financial_report")
    )
    private FinancialReport financialReport;

    @Column(name = "operating_cash_flow", precision = 19, scale = 2)
    private BigDecimal operatingCashFlow;

    @Column(name = "capex", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal capex;

    @Column(name = "free_cash_flow", precision = 19, scale = 2)
    private BigDecimal freeCashFlow;

    @Column(name = "stock_issuance", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal stockIssuance;

    @Column(name = "cash_dividends_paid", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal cashDividendsPaid;

    protected CashFlowStatement() {
    }

    private CashFlowStatement(FinancialReport financialReport) {
        this.financialReport = nonNull(financialReport, "financialReport");
    }

    public static Builder builder(FinancialReport financialReport) {
        return new Builder(financialReport);
    }

    public static final class Builder {
        private final CashFlowStatement cashFlowStatement;

        private Builder(FinancialReport financialReport) {
            this.cashFlowStatement = new CashFlowStatement(financialReport);
        }

        public Builder operatingCashFlow(BigDecimal operatingCashFlow) {
            cashFlowStatement.updateOperatingCashFlow(operatingCashFlow);
            return this;
        }

        public Builder capex(BigDecimal capex) {
            cashFlowStatement.updateCapex(capex);
            return this;
        }

        public Builder freeCashFlow(BigDecimal freeCashFlow) {
            cashFlowStatement.updateFreeCashFlow(freeCashFlow);
            return this;
        }

        public Builder stockIssuance(BigDecimal stockIssuance) {
            cashFlowStatement.updateStockIssuance(stockIssuance);
            return this;
        }

        public Builder cashDividendsPaid(BigDecimal cashDividendsPaid) {
            cashFlowStatement.updateCashDividendsPaid(cashDividendsPaid);
            return this;
        }

        public CashFlowStatement build() {
            return cashFlowStatement;
        }

    }

    public void updateOperatingCashFlow(BigDecimal operatingCashFlow) {
        this.operatingCashFlow = nonNull(operatingCashFlow, "operatingCashFlow");
    }

    public void updateCapex(BigDecimal capex) {
        this.capex = nonNegative(capex, "capex");
    }

    public void updateFreeCashFlow(BigDecimal freeCashFlow) {
        this.freeCashFlow = nonNull(freeCashFlow, "freeCashFlow");
    }

    public void updateStockIssuance(BigDecimal stockIssuance) {
        this.stockIssuance = nonNegative(stockIssuance, "stockIssuance");
    }

    public void updateCashDividendsPaid(BigDecimal cashDividendsPaid) {
        this.cashDividendsPaid = nonNegative(cashDividendsPaid, "cashDividendsPaid");
    }

}
