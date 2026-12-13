package io.orama.marketdata.securitymaster.instrument;

import io.orama.marketdata.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.positive;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "instrument_snapshot",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_instrument_snapshot_instrument_date",
        columnNames = {"instrument_id", "as_of_date"}
    )
)
@Getter
@Immutable
public class InstrumentSnapshot extends BaseEntity {

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "instrument_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_instrument_snapshot_instrument")
    )
    private Instrument instrument;

    @Column(name = "as_of_date", nullable = false, updatable = false)
    private LocalDate asOfDate;

    @Column(name = "shares_outstanding", nullable = false, updatable = false)
    @Positive
    private Long sharesOutstanding;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected InstrumentSnapshot() {
    }

    public InstrumentSnapshot(Instrument instrument, LocalDate asOfDate, Long sharesOutstanding) {
        this.instrument = nonNull(instrument, "instrument");
        this.asOfDate = nonNull(asOfDate, "asOfDate");
        this.sharesOutstanding = positive(sharesOutstanding, "sharesOutstanding");
    }

}
