package io.orama.marketdata.securitymaster.instrument;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

public interface InstrumentSnapshotRepository extends JpaRepository<InstrumentSnapshot, Long> {

    @Query(
        """
            select s
            from InstrumentSnapshot s
            where s.instrument = :instrument
            and s.asOfDate = (
                select max(s2.asOfDate)
                from InstrumentSnapshot s2
                where s2.instrument = :instrument
            )
            """
    )
    Optional<InstrumentSnapshot> findLatestByInstrument(@Param("instrument") Instrument instrument);

    @Modifying
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = """
        insert into instrument_snapshot (instrument_id, as_of_date, shares_outstanding)
        values (:instrumentId, :asOfDate, :sharesOutstanding)
        on conflict (instrument_id, as_of_date) do nothing
        """, nativeQuery = true)
    int insertIfAbsent(
        @Param("instrumentId") Long instrumentId,
        @Param("asOfDate") LocalDate asOfDate,
        @Param("sharesOutstanding") Long sharesOutstanding
    );

    Optional<InstrumentSnapshot> findByInstrumentAndAsOfDate(
        Instrument instrument,
        LocalDate asOfDate
    );

}
