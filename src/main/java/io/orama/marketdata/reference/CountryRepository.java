package io.orama.marketdata.reference;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CountryRepository extends JpaRepository<Country, String> {

    @Query(
        """
            select distinct c
            from Country c
            left join c.aliases a
            where lower(c.name) = lower(:value)
                or lower(a) = lower(:value) 
            """
    )
    Optional<Country> findByNameOrLabel(@Param("value") String value);

}
