package io.orama.marketdata.reference;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static io.orama.marketdata.common.persistence.EntityUtils.getId;
import static io.orama.marketdata.common.validation.ValidationPatterns.COUNTRY_ISO2_REGEX;
import static io.orama.marketdata.common.validation.ValidationPatterns.COUNTRY_ISO3_REGEX;

@Entity
@Table(
    name = "country",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_country_iso_code_3", columnNames = "iso_code_3")
    }
)
@Immutable
@Getter
public class Country {

    @Id
    @Column(
        name = "iso_code_2",
        nullable = false,
        updatable = false,
        length = 2
    )
    @NotNull
    @Pattern(regexp = COUNTRY_ISO2_REGEX)
    private String isoCode2;

    @Column(
        name = "iso_code_3",
        nullable = false,
        updatable = false,
        length = 3
    )
    @NotNull
    @Pattern(regexp = COUNTRY_ISO3_REGEX)
    private String isoCode3;

    @Column(
        name = "name",
        nullable = false,
        updatable = false,
        length = 128
    )
    @NotBlank
    @Size(max = 128)
    private String name;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
        name = "country_alias",
        joinColumns = @JoinColumn(
            name = "iso_code_2",
            referencedColumnName = "iso_code_2",
            nullable = false
        ),
        foreignKey = @ForeignKey(
            name = "fk_country_alias_country"
        )
    )
    @Column(
        name = "alias",
        nullable = false,
        length = 128
    )
    @Immutable
    private Set<@NotBlank @Size(max = 128) String> aliases = new HashSet<>();

    protected Country() {
    }

    public Set<String> getAliases() {
        return Collections.unmodifiableSet(aliases);
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;

        if (!(o instanceof Country country)) return false;

        String identifier = getId(this, Country::getIsoCode2);
        return identifier != null && identifier.equals(getId(country, Country::getIsoCode2));
    }

    @Override
    public final int hashCode() {
        return Country.class.hashCode();
    }
}
