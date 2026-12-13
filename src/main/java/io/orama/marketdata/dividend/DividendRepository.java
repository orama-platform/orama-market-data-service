package io.orama.marketdata.dividend;

import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.securitymaster.instrument.Instrument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface DividendRepository extends JpaRepository<Dividend, Long> {

    boolean existsByInstrumentAndExDateAndCurrency(Instrument instrument, LocalDate exDate, Currency currency);

    Optional<Dividend> findByInstrumentAndExDateAndCurrency(Instrument instrument, LocalDate exDate, Currency currency);

}
