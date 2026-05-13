package io.orama.marketdata.financials.balancesheet;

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
    name = "balance_sheet",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_balance_sheet_financial_report",
        columnNames = "financial_report_id"
    )
)
@Getter
public class BalanceSheet extends Auditable {

    @OneToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "financial_report_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_balance_sheet_financial_report")
    )
    private FinancialReport financialReport;

    @Column(name = "accounts_receivable", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal accountsReceivable;

    @Column(name = "accounts_payable", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal accountsPayable;

    @Column(name = "current_assets", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal currentAssets;

    @Column(name = "current_liabilities", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal currentLiabilities;

    @Column(name = "inventory", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal inventory;

    @Column(name = "non_current_assets", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal nonCurrentAssets;

    @Column(name = "non_current_liabilities", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal nonCurrentLiabilities;

    @Column(name = "total_assets", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal totalAssets;

    @Column(name = "total_liabilities", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal totalLiabilities;

    @Column(name = "cash_and_equivalents", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal cashAndEquivalents;

    @Column(name = "total_debt", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal totalDebt;

    @Column(name = "net_debt", precision = 19, scale = 2)
    private BigDecimal netDebt;

    @Column(name = "long_term_debt", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal longTermDebt;

    @Column(name = "stockholders_equity", precision = 19, scale = 2)
    private BigDecimal stockholdersEquity;

    @Column(name = "current_debt", precision = 19, scale = 2)
    @PositiveOrZero
    private BigDecimal currentDebt;

    protected BalanceSheet() {
    }

    private BalanceSheet(FinancialReport financialReport) {
        this.financialReport = nonNull(financialReport, "financialReport");
    }

    public static Builder builder(FinancialReport financialReport) {
        return new Builder(financialReport);
    }

    public static final class Builder {
        private final BalanceSheet balanceSheet;

        private Builder(FinancialReport financialReport) {
            this.balanceSheet = new BalanceSheet(financialReport);
        }

        public Builder accountsReceivable(BigDecimal accountsReceivable) {
            balanceSheet.updateAccountsReceivable(accountsReceivable);
            return this;
        }

        public Builder accountsPayable(BigDecimal accountsPayable) {
            balanceSheet.updateAccountsPayable(accountsPayable);
            return this;
        }

        public Builder currentAssets(BigDecimal currentAssets) {
            balanceSheet.updateCurrentAssets(currentAssets);
            return this;
        }

        public Builder currentLiabilities(BigDecimal currentLiabilities) {
            balanceSheet.updateCurrentLiabilities(currentLiabilities);
            return this;
        }

        public Builder inventory(BigDecimal inventory) {
            balanceSheet.updateInventory(inventory);
            return this;
        }

        public Builder nonCurrentAssets(BigDecimal nonCurrentAssets) {
            balanceSheet.updateNonCurrentAssets(nonCurrentAssets);
            return this;
        }

        public Builder nonCurrentLiabilities(BigDecimal nonCurrentLiabilities) {
            balanceSheet.updateNonCurrentLiabilities(nonCurrentLiabilities);
            return this;
        }

        public Builder totalAssets(BigDecimal totalAssets) {
            balanceSheet.updateTotalAssets(totalAssets);
            return this;
        }

        public Builder totalLiabilities(BigDecimal totalLiabilities) {
            balanceSheet.updateTotalLiabilities(totalLiabilities);
            return this;
        }

        public Builder cashAndEquivalents(BigDecimal cashAndEquivalents) {
            balanceSheet.updateCashAndEquivalents(cashAndEquivalents);
            return this;
        }

        public Builder totalDebt(BigDecimal totalDebt) {
            balanceSheet.updateTotalDebt(totalDebt);
            return this;
        }

        public Builder netDebt(BigDecimal netDebt) {
            balanceSheet.updateNetDebt(netDebt);
            return this;
        }

        public Builder longTermDebt(BigDecimal longTermDebt) {
            balanceSheet.updateLongTermDebt(longTermDebt);
            return this;
        }

        public Builder stockholdersEquity(BigDecimal stockholdersEquity) {
            balanceSheet.updateStockholdersEquity(stockholdersEquity);
            return this;
        }

        public Builder currentDebt(BigDecimal currentDebt) {
            balanceSheet.updateCurrentDebt(currentDebt);
            return this;
        }

        public BalanceSheet build() {
            return balanceSheet;
        }

    }

    public void updateAccountsReceivable(BigDecimal accountsReceivable) {
        this.accountsReceivable = nonNegative(accountsReceivable, "accountsReceivable");
    }

    public void updateAccountsPayable(BigDecimal accountsPayable) {
        this.accountsPayable = nonNegative(accountsPayable, "accountsPayable");
    }

    public void updateCurrentAssets(BigDecimal currentAssets) {
        this.currentAssets = nonNegative(currentAssets, "currentAssets");
    }

    public void updateCurrentLiabilities(BigDecimal currentLiabilities) {
        this.currentLiabilities = nonNegative(currentLiabilities, "currentLiabilities");
    }

    public void updateInventory(BigDecimal inventory) {
        this.inventory = nonNegative(inventory, "inventory");
    }

    public void updateNonCurrentAssets(BigDecimal nonCurrentAssets) {
        this.nonCurrentAssets = nonNegative(nonCurrentAssets, "nonCurrentAssets");
    }

    public void updateNonCurrentLiabilities(BigDecimal nonCurrentLiabilities) {
        this.nonCurrentLiabilities = nonNegative(nonCurrentLiabilities, "nonCurrentLiabilities");
    }

    public void updateTotalAssets(BigDecimal totalAssets) {
        this.totalAssets = nonNegative(totalAssets, "totalAssets");
    }

    public void updateTotalLiabilities(BigDecimal totalLiabilities) {
        this.totalLiabilities = nonNegative(totalLiabilities, "totalLiabilities");
    }

    public void updateCashAndEquivalents(BigDecimal cashAndEquivalents) {
        this.cashAndEquivalents = nonNegative(cashAndEquivalents, "cashAndEquivalents");
    }

    public void updateTotalDebt(BigDecimal totalDebt) {
        this.totalDebt = nonNegative(totalDebt, "totalDebt");
    }

    public void updateNetDebt(BigDecimal netDebt) {
        this.netDebt = nonNull(netDebt, "netDebt");
    }

    public void updateLongTermDebt(BigDecimal longTermDebt) {
        this.longTermDebt = nonNegative(longTermDebt, "longTermDebt");
    }

    public void updateStockholdersEquity(BigDecimal stockholdersEquity) {
        this.stockholdersEquity = nonNull(stockholdersEquity, "stockholdersEquity");
    }

    public void updateCurrentDebt(BigDecimal currentDebt) {
        this.currentDebt = nonNegative(currentDebt, "currentDebt");
    }

}
