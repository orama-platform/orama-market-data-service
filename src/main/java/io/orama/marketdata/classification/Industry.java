package io.orama.marketdata.classification;

import io.orama.marketdata.common.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "industry",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_industry_sector_name",
        columnNames = {"sector_id", "name"}
    )
)
@Immutable
@Getter
public class Industry extends BaseEntity {

    @Column(name = "name", nullable = false, updatable = false, length = 128)
    @NotBlank
    @Size(max = 128)
    private String name;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "sector_id",
        referencedColumnName = "id",
        nullable = false,
        updatable = false
    )
    private Sector sector;

    @ElementCollection(fetch = LAZY)
    @CollectionTable(
        name = "industry_alias",
        joinColumns = @JoinColumn(
            name = "industry_id",
            referencedColumnName = "id",
            nullable = false
        )
    )
    @Column(name = "alias", nullable = false, length = 128)
    @Immutable
    private Set<@NotBlank @Size(max = 128) String> aliases = new HashSet<>();

    protected Industry() {
    }

    public Set<String> getAliases() {
        return Collections.unmodifiableSet(aliases);
    }

}
