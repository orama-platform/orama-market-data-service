package io.orama.marketdata.securitymaster.instrument;

import io.orama.marketdata.common.persistence.Auditable;
import io.orama.marketdata.securitymaster.corporate.Corporate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import org.hibernate.annotations.NaturalId;

import static io.orama.marketdata.common.validation.ValidationPatterns.ISIN;
import static io.orama.marketdata.common.validation.ValidationPatterns.ISIN_REGEX;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.validRegex;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "instrument",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_instrument_isin",
        columnNames = "isin"
    )
)
@Getter
public class Instrument extends Auditable {

    @NaturalId
    @Column(name = "isin", nullable = false, unique = true, updatable = false, length = 12)
    @Pattern(regexp = ISIN_REGEX)
    @NotBlank
    private String isin;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "corporate_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_instrument_corporate")
    )
    private Corporate corporate;

    protected Instrument() {
    }

    public Instrument(String isin, Corporate corporate) {
        this.isin = validRegex(isin, ISIN, "isin");
        this.corporate = nonNull(corporate, "corporate");
    }

}
