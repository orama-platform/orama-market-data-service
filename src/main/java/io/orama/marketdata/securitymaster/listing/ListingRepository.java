package io.orama.marketdata.securitymaster.listing;

import io.orama.marketdata.reference.Exchange;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ListingRepository extends JpaRepository<Listing, Long> {

    Optional<Listing> findByTickerAndExchangeAndInstrumentIsin(String ticker, Exchange exchange, String isin);

    @Query("""
        select l.id as listingId, l.ticker as ticker, e as exchange, u.id as universeListingId
        from Quote q
        join q.listing l
        join l.instrument i
        join l.exchange e
        join UniverseListing u on u.exchange = e and u.ticker = l.ticker and u.isin = i.isin
        where i.corporate.id = :corporateId
            and e.id in :supportedExchangeIds
            and u.identityChangedAt is null
            and not exists (
                select 1 from Listing other
                where other.exchange = e and other.ticker = l.ticker and other.instrument <> i
            )
        group by l.id, l.ticker, e, u.id
        order by max(q.createdAt) desc, l.id
        """)
    List<StatementSource> findQuotedStatementSources(
        @Param("corporateId") Long corporateId,
        @Param("supportedExchangeIds") Collection<Long> supportedExchangeIds,
        Pageable pageable
    );

    @Query(value = """
        select u.id from listing l
        join instrument i on i.id = l.instrument_id
        join universe_listing u on u.exchange_id = l.exchange_id and u.ticker = l.ticker and u.isin = i.isin
        where l.id = :listingId and u.id = :universeListingId and u.identity_changed_at is null
            and not exists (
                select 1 from listing other
                where other.exchange_id = l.exchange_id and other.ticker = l.ticker
                    and other.instrument_id <> l.instrument_id
            )
        for share of u
        """, nativeQuery = true)
    Optional<Long> lockUnambiguousActiveUniverseListing(
        @Param("listingId") Long listingId,
        @Param("universeListingId") Long universeListingId
    );

    // Use a single active, unambiguous listing to avoid alternating amounts across venues.
    @Query(value = """
        select u.id
        from listing l
        join instrument i on i.id = l.instrument_id
        join universe_listing u on u.exchange_id = l.exchange_id and u.ticker = l.ticker and u.isin = i.isin
        where l.id = :listingId
          and u.identity_changed_at is null
          and not exists (
              select 1 from listing other
              where other.exchange_id = l.exchange_id and other.ticker = l.ticker
                and other.instrument_id <> l.instrument_id
          )
          and not exists (
              select 1 from listing earlier
              join universe_listing active on active.exchange_id = earlier.exchange_id
                  and active.ticker = earlier.ticker and active.isin = i.isin
              where earlier.instrument_id = l.instrument_id and earlier.id < l.id
                and active.identity_changed_at is null
                and exists (
                    select 1 from exchange_identifier ei join provider p on p.id = ei.provider_id
                    where ei.exchange_id = earlier.exchange_id and p.code = 'YAHOO'
                )
                and not exists (
                    select 1 from listing other
                    where other.exchange_id = earlier.exchange_id and other.ticker = earlier.ticker
                      and other.instrument_id <> earlier.instrument_id
                )
          )
        for share of u
        """, nativeQuery = true)
    Optional<Long> lockDividendSource(@Param("listingId") Long listingId);

    interface StatementSource {
        Long getListingId();
        String getTicker();
        Exchange getExchange();
        Long getUniverseListingId();
    }
}
