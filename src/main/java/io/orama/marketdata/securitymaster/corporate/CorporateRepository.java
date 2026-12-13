package io.orama.marketdata.securitymaster.corporate;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CorporateRepository extends JpaRepository<Corporate, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        select c
        from Corporate c
        where (:lei is not null and c.lei = :lei)
            or (:cik is not null and c.cik = :cik)
        """
    )
    Optional<Corporate> findByIdentifiers(
        @Param("lei") String lei,
        @Param("cik") String cik
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        select c
        from Corporate c
        where c.id = (
            select i.corporate.id
            from Instrument i
            where i.isin = :isin)
        """)
    Optional<Corporate> findForUpdateByIsin(@Param("isin") String isin);

}
