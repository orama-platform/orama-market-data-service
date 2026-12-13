package io.orama.marketdata.data;

import io.orama.marketdata.data.dto.DividendDistribution;
import io.orama.marketdata.exchange.Exchange;

import java.util.List;

public interface DividendProvider {

    List<DividendDistribution> fetchDividends(String ticker, Exchange exchange);

}
