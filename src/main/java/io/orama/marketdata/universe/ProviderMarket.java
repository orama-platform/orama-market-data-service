package io.orama.marketdata.universe;

import io.orama.marketdata.common.persistence.BaseEntity;
import io.orama.marketdata.provider.Provider;
import io.orama.marketdata.reference.Exchange;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.validUppercaseText;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "provider_market",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_provider_market_provider_code",
        columnNames = {"provider_id", "code"}
    )
)
@Getter
public class ProviderMarket extends BaseEntity {

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "provider_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_provider_market_provider")
    )
    private Provider provider;

    @Column(name = "code", nullable = false, updatable = false, length = 32)
    @NotBlank
    @Size(max = 32)
    private String code;


    @ManyToMany(fetch = LAZY)
    @JoinTable(
        name = "provider_market_exchange",
        joinColumns = @JoinColumn(
            name = "provider_market_id",
            foreignKey = @ForeignKey(name = "fk_provider_market_exchange_provider_market")
        ),
        inverseJoinColumns = @JoinColumn(
            name = "exchange_id",
            foreignKey = @ForeignKey(name = "fk_provider_market_exchange_exchange")
        )
    )
    private Set<Exchange> exchanges = new HashSet<>();

    protected ProviderMarket() {
    }

    public ProviderMarket(Provider provider, String code) {
        this.provider = nonNull(provider, "provider");
        this.code = validUppercaseText(code, "code", 32);
    }

    public Set<Exchange> getExchanges() {
        return Collections.unmodifiableSet(exchanges);
    }

}
