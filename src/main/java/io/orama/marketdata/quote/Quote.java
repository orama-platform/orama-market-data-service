package io.orama.marketdata.quote;

import io.orama.marketdata.common.persistence.BaseEntity;
import io.orama.marketdata.securitymaster.listing.Listing;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static io.orama.marketdata.common.validation.DomainChecks.nonNegative;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.Errors.INVALID_RANGE_ERROR;

@Entity
@Table(
    name = "quote",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_quote_listing_as_of",
        columnNames = {"listing_id", "as_of_ts"}
    )
)
@Getter
public class Quote extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "listing_id",
        nullable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_quote_listing")
    )
    private Listing listing;

    @Column(name = "as_of_ts", nullable = false, updatable = false)
    private OffsetDateTime asOfTs;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "price", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal price;

    @Column(name = "day_high", precision = 19, scale = 4)
    private BigDecimal dayHigh;

    @Column(name = "day_low", precision = 19, scale = 4)
    private BigDecimal dayLow;

    @Column(name = "fifty_two_week_high", precision = 19, scale = 4)
    private BigDecimal fiftyTwoWeekHigh;

    @Column(name = "fifty_two_week_low", precision = 19, scale = 4)
    private BigDecimal fiftyTwoWeekLow;

    @Column(name = "change_percent", precision = 19, scale = 4)
    private BigDecimal changePercent;

    protected Quote() {
    }

    public Quote(
        Listing listing,
        BigDecimal price,
        OffsetDateTime asOfTs
    ) {
        this.listing = nonNull(listing, "listing");
        this.price = nonNegative(price, "price");
        this.asOfTs = nonNull(asOfTs, "asOfTs");
    }

    public Quote(
        Listing listing,
        BigDecimal price,
        OffsetDateTime asOfTs,
        BigDecimal dayHigh,
        BigDecimal dayLow,
        BigDecimal fiftyTwoWeekHigh,
        BigDecimal fiftyTwoWeekLow
    ) {
        this(listing, price, asOfTs);
        if (dayHigh != null)
            updateDayHigh(dayHigh);
        if (dayLow != null)
            updateDayLow(dayLow);
        if (fiftyTwoWeekHigh != null)
            updateFiftyTwoWeekHigh(fiftyTwoWeekHigh);
        if (fiftyTwoWeekLow != null)
            updateFiftyTwoWeekLow(fiftyTwoWeekLow);
    }

    public void updateDayHigh(BigDecimal dayHigh) {
        BigDecimal validated = nonNegative(dayHigh, "dayHigh");

        if (dayLow != null && validated.compareTo(dayLow) < 0)
            throw new IllegalArgumentException(INVALID_RANGE_ERROR.formatted("dayHigh"));

        this.dayHigh = validated;
    }

    public void updateDayLow(BigDecimal dayLow) {
        BigDecimal validated = nonNegative(dayLow, "dayLow");

        if (dayHigh != null && dayHigh.compareTo(validated) < 0)
            throw new IllegalArgumentException(INVALID_RANGE_ERROR.formatted("dayLow"));

        this.dayLow = validated;
    }

    public void updateFiftyTwoWeekHigh(BigDecimal fiftyTwoWeekHigh) {
        BigDecimal validated = nonNegative(fiftyTwoWeekHigh, "fiftyTwoWeekHigh");

        if (fiftyTwoWeekLow != null && validated.compareTo(fiftyTwoWeekLow) < 0)
            throw new IllegalArgumentException(INVALID_RANGE_ERROR.formatted("fiftyTwoWeekHigh"));

        this.fiftyTwoWeekHigh = validated;
    }

    public void updateFiftyTwoWeekLow(BigDecimal fiftyTwoWeekLow) {
        BigDecimal validated = nonNegative(fiftyTwoWeekLow, "fiftyTwoWeekLow");

        if (fiftyTwoWeekHigh != null && fiftyTwoWeekHigh.compareTo(validated) < 0)
            throw new IllegalArgumentException(INVALID_RANGE_ERROR.formatted("fiftyTwoWeekLow"));

        this.fiftyTwoWeekLow = validated;
    }

    public void updateChangePercent(BigDecimal changePercent) {
        BigDecimal validated = nonNull(changePercent, "changePercent");

        if (validated.compareTo(BigDecimal.valueOf(-1)) < 0)
            throw new IllegalArgumentException(INVALID_RANGE_ERROR.formatted("changePercent"));
        this.changePercent = validated;
    }

}
