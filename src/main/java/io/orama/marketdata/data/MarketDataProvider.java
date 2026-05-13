package io.orama.marketdata.data;

import io.orama.marketdata.data.dto.CorporateSnapshot;
import io.orama.marketdata.exchange.Exchange;

public interface MarketDataProvider {
    /** Returns a snapshot whose provider symbol and exchange have been verified for the requested listing. */
    CorporateSnapshot fetchSnapshot(String ticker, Exchange exchange);
}
