package io.orama.marketdata.reference;

import io.orama.marketdata.common.persistence.BaseEntity;
import io.orama.marketdata.provider.Provider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.validUppercaseText;

@Entity
@Table(
    name = "exchange_identifier",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_xid_provider_code",
        columnNames = {"provider_id", "provider_code"}
    )
)
@Getter
public class ExchangeIdentifier extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "exchange_id",
        referencedColumnName = "id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_xid_exchange")
    )
    private Exchange exchange;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "provider_id",
        referencedColumnName = "id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_xid_provider")
    )
    private Provider provider;

    @Column(name = "provider_code", nullable = false, updatable = false, length = 32)
    @NotBlank
    @Size(max = 32)
    private String providerCode;

    @Column(name = "suffix", length = 16)
    @Size(max = 16)
    private String suffix;

    protected ExchangeIdentifier() {
    }

    public ExchangeIdentifier(Exchange exchange, Provider provider, String providerCode) {
        this.exchange = nonNull(exchange, "exchange");
        this.provider = nonNull(provider, "provider");
        this.providerCode = validUppercaseText(providerCode, "provider code", 32);
    }

    public ExchangeIdentifier(Exchange exchange, Provider provider, String providerCode, String suffix) {
        this(exchange, provider, providerCode);
        this.suffix = validUppercaseText(suffix, "suffix", 16);
    }
}
