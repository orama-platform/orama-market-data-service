package io.orama.marketdata.financials;

import io.orama.marketdata.common.FinancialPeriodType;
import io.orama.marketdata.common.persistence.Auditable;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.securitymaster.corporate.Corporate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.time.LocalDate;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.positive;
import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "financial_report",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_financial_report_corporate_period_date",
        columnNames = {"corporate_id", "period_type", "report_date"}
    )
)
@Getter
@Immutable
public class FinancialReport extends Auditable {

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "corporate_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_financial_report_corporate")
    )
    private Corporate corporate;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "currency",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_financial_report_currency")
    )
    private Currency currency;

    @Column(name = "report_date", nullable = false, updatable = false)
    private LocalDate reportDate;

    @Column(name = "fiscal_year", nullable = false, updatable = false)
    private Integer fiscalYear;

    @Enumerated(STRING)
    @Column(name = "period_type", nullable = false, updatable = false)
    private FinancialPeriodType periodType;

    protected FinancialReport() {
    }

    public FinancialReport(
        Corporate corporate,
        Currency currency,
        LocalDate reportDate,
        FinancialPeriodType periodType,
        Integer fiscalYear
    ) {
        this.corporate = nonNull(corporate, "corporate");
        this.currency = nonNull(currency, "currency");
        this.reportDate = nonNull(reportDate, "reportDate");
        this.periodType = nonNull(periodType, "periodType");
        this.fiscalYear = positive(fiscalYear, "fiscalYear");
    }

}
