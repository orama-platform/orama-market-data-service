package io.orama.marketdata.reference;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;

import static io.orama.marketdata.common.persistence.EntityUtils.getId;
import static io.orama.marketdata.common.validation.ValidationPatterns.CURRENCY_CODE_REGEX;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static jakarta.persistence.FetchType.LAZY;
import static java.math.BigDecimal.ONE;

@Entity
@Table(name = "currency")
@Immutable
@Getter
public class Currency {

    @Id
    @Column(name = "code", nullable = false, updatable = false, length = 3)
    @NotNull
    @Pattern(regexp = CURRENCY_CODE_REGEX)
    private String code;

    @Column(name = "name", nullable = false, updatable = false, length = 64)
    @Size(max = 64)
    @NotBlank
    private String name;

    @Column(name = "symbol", updatable = false, length = 8)
    @Size(max = 8)
    private String symbol;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(
        name = "parent_code",
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_currency_parent_currency")
    )
    private Currency parent;

    @Column(
        name = "factor",
        nullable = false,
        updatable = false,
        precision = 19,
        scale = 8
    )
    private BigDecimal factor = ONE;

    protected Currency() {
    }

    public Currency getRootCurrency() {
        return parent == null ? this : parent;
    }

    public BigDecimal toRootAmount(BigDecimal amount) {
        return nonNull(amount, "amount").multiply(factor);
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;

        if (!(o instanceof Currency currency)) return false;

        String identifier = getId(this, Currency::getCode);
        return identifier != null && identifier.equals(getId(currency, Currency::getCode));
    }

    @Override
    public final int hashCode() {
        return Currency.class.hashCode();
    }
}
