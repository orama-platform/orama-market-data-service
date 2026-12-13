package io.orama.marketdata.dividend;

import io.orama.marketdata.provider.model.DividendDistribution;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.reference.CurrencyRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.List;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Repository
@Slf4j
public class DividendWriter {

    private final JdbcTemplate jdbc;
    private final CurrencyRepository currencies;

    public DividendWriter(JdbcTemplate jdbc, CurrencyRepository currencies) {
        this.jdbc = jdbc;
        this.currencies = currencies;
    }

    @Transactional(propagation = MANDATORY)
    public void upsert(long instrumentId, List<DividendDistribution> distributions) {
        if (distributions.isEmpty())
            return;

        var denominations = new HashMap<String, Optional<Currency>>();
        var amounts = new LinkedHashMap<Key, BigDecimal>();
        var conflicts = new HashSet<Key>();
        for (var distribution : distributions) {
            var denomination = denominations.computeIfAbsent(distribution.currency(), currencies::findById);
            if (denomination.isEmpty()) {
                log.warn("Skipping dividend for instrument {} on {}: unsupported currency {}",
                    instrumentId, distribution.exDate(), distribution.currency());
                continue;
            }

            var currency = denomination.orElseThrow();
            var key = new Key(distribution.exDate(), currency.getRootCurrency().getCode());
            var amount = currency.toRootAmount(distribution.amountPerShare()).stripTrailingZeros();
            if (amount.scale() > 12 || (long) amount.precision() - amount.scale() > 15 || amount.signum() <= 0) {
                log.warn("Skipping dividend for instrument {} on {} in {}: amount exceeds stored precision",
                    instrumentId, key.exDate(), key.currency());
                continue;
            }

            var previous = amounts.putIfAbsent(key, amount.setScale(12, RoundingMode.UNNECESSARY));
            if (previous != null && previous.compareTo(amount) != 0 && conflicts.add(key))
                log.warn("Skipping conflicting dividends for instrument {} on {} in {}",
                    instrumentId, key.exDate(), key.currency());
        }

        amounts.keySet().removeAll(conflicts);
        if (amounts.isEmpty())
            return;

        jdbc.batchUpdate("""
            insert into dividend (instrument_id, ex_date, currency, rate)
            values (?, ?, ?, ?)
            on conflict on constraint uk_dividend_instrument_ex_date_currency
            do update set rate = excluded.rate
            where dividend.rate is distinct from excluded.rate
            """, amounts.entrySet(), 100, (statement, entry) -> {
            statement.setLong(1, instrumentId);
            statement.setObject(2, entry.getKey().exDate());
            statement.setString(3, entry.getKey().currency());
            statement.setBigDecimal(4, entry.getValue());
        });
    }

    private record Key(LocalDate exDate, String currency) {}
}
