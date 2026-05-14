package io.orama.marketdata.exchange;

import io.orama.marketdata.common.persistence.BaseEntity;
import io.orama.marketdata.country.Country;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.NaturalId;

import static io.orama.marketdata.common.validation.ValidationPatterns.MIC_REGEX;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.validMic;
import static io.orama.marketdata.common.validation.DomainChecks.validText;

@Entity
@Table(
    name = "exchange",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_exchange_mic", columnNames = "mic")
    }
)
@Getter
@Immutable
public class Exchange extends BaseEntity {

    @Column(name = "name", nullable = false, updatable = false, length = 256)
    @NotBlank
    @Size(max = 256)
    private String name;

    @NaturalId
    @Column(name = "mic", nullable = false, updatable = false, length = 4)
    @Pattern(regexp = MIC_REGEX)
    @NotNull
    private String mic;

    @ManyToOne(
        optional = false,
        fetch = FetchType.LAZY
    )
    @JoinColumn(
        name = "country_code",
        referencedColumnName = "iso_code_2",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_exchange_country")
    )
    @NotNull
    private Country country;

    protected Exchange() {
    }

    public Exchange(String name, String mic, Country country) {
        this.name = validName(name);
        this.mic = validMic(mic);
        this.country = nonNull(country, "country");
    }

    private static String validName(String name) {
        return validText(name, "name", 256);
    }

}
