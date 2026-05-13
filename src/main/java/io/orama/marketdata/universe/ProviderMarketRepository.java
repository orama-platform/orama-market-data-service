package io.orama.marketdata.universe;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProviderMarketRepository extends JpaRepository<ProviderMarket, Long> {

    @Query("""
         select distinct pm
         from ProviderMarket  pm
         join fetch pm.provider
         left join fetch pm.exchanges
         where pm.id = :marketId
        """
    )
    Optional<ProviderMarket> findForReconciliation(@Param("marketId") Long marketId);

}
