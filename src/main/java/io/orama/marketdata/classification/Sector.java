package io.orama.marketdata.classification;

import io.orama.marketdata.common.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "sector")
@Immutable
@Getter
public class Sector extends BaseEntity {

    @Column(name = "name", unique = true, nullable = false, updatable = false, length = 128)
    @NotBlank
    @Size(max = 128)
    private String name;

    @ElementCollection(fetch = LAZY)
    @CollectionTable(
        name = "sector_alias",
        joinColumns = @JoinColumn(
            name = "sector_id",
            referencedColumnName = "id",
            nullable = false
        ),
        foreignKey = @ForeignKey(name = "fk_sector_alias_sector")
    )
    @Column(name = "alias",  nullable = false, length = 128)
    @Immutable
    private Set<@NotBlank @Size(max = 128) String> aliases = new HashSet<>();

    protected Sector() {}

    public Set<String> getAliases() {
        return Collections.unmodifiableSet(aliases);
    }

}
