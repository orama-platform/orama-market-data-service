package io.orama.marketdata.securitymaster.listing;

import io.orama.marketdata.common.persistence.Auditable;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.reference.Exchange;
import io.orama.marketdata.securitymaster.instrument.Instrument;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.validUppercaseText;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "listing",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_listing_exchange_ticker_instrument",
            columnNames = {"exchange_id", "ticker", "instrument_id"}
        )
    }
)
@Getter
public class Listing extends Auditable {
    public static final int TICKER_MAX_LENGTH = 32;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "instrument_id", nullable = false, updatable = false)
    private Instrument instrument;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "exchange_id", nullable = false, updatable = false)
    private Exchange exchange;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(
        name = "trading_currency",
        referencedColumnName = "code",
        nullable = false
    )
    private Currency currency;

    @Column(name = "ticker", nullable = false, length = TICKER_MAX_LENGTH)
    @Size(max = TICKER_MAX_LENGTH)
    @NotBlank
    private String ticker;

    protected Listing() {
    }

    public Listing(Instrument instrument, Exchange exchange, Currency currency, String ticker) {
        this.instrument = nonNull(instrument, "instrument");
        this.exchange = nonNull(exchange, "exchange");
        this.currency = nonNull(currency, "currency");
        this.ticker = validUppercaseText(ticker, "ticker", TICKER_MAX_LENGTH);
    }

    public void updateTicker(String ticker) {
        this.ticker = validUppercaseText(ticker, "ticker", TICKER_MAX_LENGTH);
    }

    public void updateCurrency(Currency currency) {
        this.currency = nonNull(currency, "currency");
    }

}
