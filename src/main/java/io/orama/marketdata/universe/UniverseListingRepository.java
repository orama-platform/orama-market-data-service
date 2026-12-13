package io.orama.marketdata.universe;

import io.orama.marketdata.reference.Exchange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface UniverseListingRepository extends JpaRepository<UniverseListing, Long> {

    List<UniverseListing> findByExchangeIn(Collection<Exchange> exchanges);

}
