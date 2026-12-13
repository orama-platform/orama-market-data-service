package io.orama.marketdata.universe;

import io.orama.marketdata.common.persistence.Auditable;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.reference.Exchange;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.time.OffsetDateTime;

import static io.orama.marketdata.common.validation.ValidationPatterns.ISIN;
import static io.orama.marketdata.common.validation.ValidationPatterns.ISIN_REGEX;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.validRegex;
import static io.orama.marketdata.common.validation.DomainChecks.validUppercaseText;
import static io.orama.marketdata.securitymaster.listing.Listing.TICKER_MAX_LENGTH;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "universe_listing",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_universe_listing_exchange_ticker",
        columnNames = {"exchange_id", "ticker"}
    )
)
@Getter
public class UniverseListing extends Auditable {

    @Column(name = "ticker", nullable = false, updatable = false, length = TICKER_MAX_LENGTH)
    @Size(max = TICKER_MAX_LENGTH)
    @NotBlank
    private String ticker;

    @Column(name = "isin", nullable = false, length = 12)
    @Pattern(regexp = ISIN_REGEX)
    @NotBlank
    private String isin;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "exchange_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_universe_listing_exchange")
    )
    private Exchange exchange;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "currency",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_universe_listing_currency")
    )
    private Currency currency;

    @Column(name = "identity_changed_at", insertable = false, updatable = false)
    private OffsetDateTime identityChangedAt;

    protected UniverseListing() {
    }

    public UniverseListing(
        String ticker,
        String isin,
        Exchange exchange,
        Currency currency
    ) {
        this.ticker = validUppercaseText(ticker, "ticker", TICKER_MAX_LENGTH);
        this.isin = validRegex(isin, ISIN, "isin");
        this.exchange = nonNull(exchange, "exchange");
        this.currency = nonNull(currency, "currency");
    }

    public void updateReferenceData(String isin, Currency currency) {
        String validIsin = validRegex(isin, ISIN, "isin");
        Currency validCurrency = nonNull(currency, "currency");

        this.isin = validIsin;
        this.currency = validCurrency;
    }

}
