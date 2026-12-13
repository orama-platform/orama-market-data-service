package io.orama.marketdata.dividend;

import io.orama.marketdata.common.persistence.Auditable;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.securitymaster.instrument.Instrument;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Positive;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.positive;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "dividend",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_dividend_instrument_ex_date_currency",
        columnNames = {"instrument_id", "ex_date", "currency"}
    )
)
@Getter
public class Dividend extends Auditable {

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "instrument_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_dividend_instrument")
    )
    private Instrument instrument;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "currency",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_dividend_currency")
    )
    private Currency currency;

    @Column(name = "ex_date", nullable = false, updatable = false)
    private LocalDate exDate;

    @Column(name = "rate", nullable = false, updatable = false, precision = 27, scale = 12)
    @Positive
    private BigDecimal rate;

    @Column(name = "payout_ratio", precision = 9, scale = 6)
    private BigDecimal payoutRatio;

    protected Dividend() {
    }

    public Dividend(Instrument instrument, Currency currency, LocalDate exDate, BigDecimal rate) {
        this.instrument = nonNull(instrument, "instrument");
        this.currency = nonNull(currency, "currency");
        this.exDate = nonNull(exDate, "exDate");
        this.rate = positive(rate, "rate");
    }

    public void updatePayoutRatio(BigDecimal payoutRatio) {
        this.payoutRatio = nonNull(payoutRatio, "payoutRatio");
    }

}
