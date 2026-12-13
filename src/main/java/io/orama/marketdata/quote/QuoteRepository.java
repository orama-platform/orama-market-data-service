package io.orama.marketdata.quote;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

public interface QuoteRepository extends JpaRepository<Quote, Long> {

    /**
     * Reads the latest quote in the consumer's inclusive market-time window.
     * The consumer supplies the oldest acceptable quote time for the listing's market.
     */
    @Transactional(readOnly = true)
    Optional<Quote> findFirstByListingIdAndAsOfTsBetweenOrderByAsOfTsDesc(
        Long listingId,
        OffsetDateTime oldestAcceptableMarketTime,
        OffsetDateTime evaluationTime
    );

    @Modifying
    @Transactional(propagation = Propagation.MANDATORY)
    @NativeQuery(
        """
            insert into quote(listing_id, as_of_ts, price, day_low, day_high, fifty_two_week_low, fifty_two_week_high, change_percent)
                    values (:listingId, :asOf, :price, :dayLow, :dayHigh, :yearLow, :yearHigh, :changePercent)
                    on conflict (listing_id, as_of_ts) do nothing
            """
    )
    int insertIfAbsent(
        @Param("listingId") Long listingId,
        @Param("asOf") OffsetDateTime asOf,
        @Param("price") BigDecimal price,
        @Param("dayLow") BigDecimal dayLow,
        @Param("dayHigh") BigDecimal dayHigh,
        @Param("yearLow") BigDecimal yearLow,
        @Param("yearHigh") BigDecimal yearHigh,
        @Param("changePercent") BigDecimal changePercent
    );

}
