package io.orama.marketdata.financials.income;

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
    name = "income_statement",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_income_statement_financial_report",
        columnNames = "financial_report_id"
    )
)
@Getter
public class IncomeStatement extends Auditable {

    @OneToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "financial_report_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_income_statement_financial_report")
    )
    private FinancialReport financialReport;

    @Column(name = "revenue", precision = 19, scale = 2)
    private BigDecimal revenue;

    @Column(name = "ebit", precision = 19, scale = 2)
    private BigDecimal ebit;

    @Column(name = "ebitda", precision = 19, scale = 2)
    private BigDecimal ebitda;

    @Column(name = "net_income", precision = 19, scale = 2)
    private BigDecimal netIncome;

    @Column(name = "operating_expenses", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal operatingExpenses;

    @Column(name = "cost_of_revenue", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal costOfRevenue;

    @Column(name = "interest_expenses", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal interestExpenses;

    @Column(name = "interest_income", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal interestIncome;

    @Column(name = "gross_profit", precision = 19, scale = 2)
    private BigDecimal grossProfit;

    @Column(name = "pretax_income", precision = 19, scale = 2)
    private BigDecimal pretaxIncome;

    @Column(name = "tax_provision", precision = 19, scale = 2)
    private BigDecimal taxProvision;

    @Column(name = "diluted_eps", precision = 19, scale = 4)
    private BigDecimal dilutedEps;

    protected IncomeStatement() {
    }

    private IncomeStatement(FinancialReport financialReport) {
        this.financialReport = nonNull(financialReport, "financialReport");
    }

    public static Builder builder(FinancialReport financialReport) {
        return new Builder(financialReport);
    }

    public static final class Builder {
        private final IncomeStatement incomeStatement;

        private Builder(FinancialReport financialReport) {
            this.incomeStatement = new IncomeStatement(financialReport);
        }

        public Builder revenue(BigDecimal revenue) {
            incomeStatement.updateRevenue(revenue);
            return this;
        }

        public Builder ebit(BigDecimal ebit) {
            incomeStatement.updateEbit(ebit);
            return this;
        }

        public Builder ebitda(BigDecimal ebitda) {
            incomeStatement.updateEbitda(ebitda);
            return this;
        }

        public Builder netIncome(BigDecimal netIncome) {
            incomeStatement.updateNetIncome(netIncome);
            return this;
        }

        public Builder operatingExpenses(BigDecimal operatingExpenses) {
            incomeStatement.updateOperatingExpenses(operatingExpenses);
            return this;
        }

        public Builder costOfRevenue(BigDecimal costOfRevenue) {
            incomeStatement.updateCostOfRevenue(costOfRevenue);
            return this;
        }

        public Builder interestExpenses(BigDecimal interestExpenses) {
            incomeStatement.updateInterestExpenses(interestExpenses);
            return this;
        }

        public Builder interestIncome(BigDecimal interestIncome) {
            incomeStatement.updateInterestIncome(interestIncome);
            return this;
        }

        public Builder grossProfit(BigDecimal grossProfit) {
            incomeStatement.updateGrossProfit(grossProfit);
            return this;
        }

        public Builder pretaxIncome(BigDecimal pretaxIncome) {
            incomeStatement.updatePretaxIncome(pretaxIncome);
            return this;
        }

        public Builder taxProvision(BigDecimal taxProvision) {
            incomeStatement.updateTaxProvision(taxProvision);
            return this;
        }

        public Builder dilutedEps(BigDecimal dilutedEps) {
            incomeStatement.updateDilutedEps(dilutedEps);
            return this;
        }

        public IncomeStatement build() {
            return incomeStatement;
        }

    }

    public void updateRevenue(BigDecimal revenue) {
        this.revenue = nonNegative(revenue, "revenue");
    }

    public void updateEbit(BigDecimal ebit) {
        this.ebit = nonNull(ebit, "ebit");
    }

    public void updateEbitda(BigDecimal ebitda) {
        this.ebitda = nonNull(ebitda, "ebitda");
    }

    public void updateNetIncome(BigDecimal netIncome) {
        this.netIncome = nonNull(netIncome, "netIncome");
    }

    public void updateOperatingExpenses(BigDecimal operatingExpenses) {
        this.operatingExpenses = nonNegative(operatingExpenses, "operatingExpenses");
    }

    public void updateCostOfRevenue(BigDecimal costOfRevenue) {
        this.costOfRevenue = nonNegative(costOfRevenue, "costOfRevenue");
    }

    public void updateInterestExpenses(BigDecimal interestExpenses) {
        this.interestExpenses = nonNegative(interestExpenses, "interestExpenses");
    }

    public void updateInterestIncome(BigDecimal interestIncome) {
        this.interestIncome = nonNegative(interestIncome, "interestIncome");
    }

    public void updateGrossProfit(BigDecimal grossProfit) {
        this.grossProfit = nonNull(grossProfit, "grossProfit");
    }

    public void updatePretaxIncome(BigDecimal pretaxIncome) {
        this.pretaxIncome = nonNull(pretaxIncome, "pretaxIncome");
    }

    public void updateTaxProvision(BigDecimal taxProvision) {
        this.taxProvision = nonNull(taxProvision, "taxProvision");
    }

    public void updateDilutedEps(BigDecimal dilutedEps) {
        this.dilutedEps = nonNull(dilutedEps, "dilutedEps");
    }

}
