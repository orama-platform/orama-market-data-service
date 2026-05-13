package io.orama.marketdata.classification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface IndustryRepository extends JpaRepository<Industry, Long> {

    @Query(
        value = """
            select distinct i
            from Industry i
            left join i.aliases a
            where lower(i.name) = lower(:value)
                or lower (a) = lower(:value)
            """)
    Optional<Industry> findByNameOrLabel(@Param("value") String value);

}
