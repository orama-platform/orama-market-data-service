package io.orama.marketdata.provider.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.notBlank;
import static io.orama.marketdata.common.validation.DomainChecks.positive;

public record DividendDistribution(LocalDate exDate, BigDecimal amountPerShare, String currency) {

    public DividendDistribution {
        nonNull(exDate, "exDate");
        positive(amountPerShare, "amountPerShare");
        notBlank(currency, "currency");
    }

}
