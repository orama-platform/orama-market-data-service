package io.orama.marketdata.reference;

import io.orama.marketdata.provider.Provider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExchangeIdentifierRepository extends JpaRepository<ExchangeIdentifier, Long> {

    List<ExchangeIdentifier> findByProviderAndExchangeIn(
        Provider provider,
        Collection<Exchange> exchanges
    );

    @Query(
        """
                select distinct coalesce(ei.suffix, '')
                from ExchangeIdentifier ei
                where ei.provider.code = :provider
                and ei.exchange = :exchange
            """
    )
    Optional<String> findSuffixByProviderAndExchange(
        @Param("provider") String provider,
        @Param("exchange") Exchange exchange
    );

    @Query("""
        select ei.providerCode
        from ExchangeIdentifier ei
        where ei.provider.code = :provider and ei.exchange = :exchange
        """)
    List<String> findProviderCodesByProviderAndExchange(
        @Param("provider") String provider,
        @Param("exchange") Exchange exchange
    );

    @Query("""
        select distinct ei.exchange.id
        from ExchangeIdentifier ei
        where ei.provider.code = :provider
        """)
    List<Long> findSupportedExchangeIdsByProvider(@Param("provider") String provider);

}
