package io.orama.marketdata.provider;

import io.orama.marketdata.provider.model.DividendDistribution;
import io.orama.marketdata.reference.Exchange;

import java.util.List;

public interface DividendProvider {

    List<DividendDistribution> fetchDividends(String ticker, Exchange exchange);

}
