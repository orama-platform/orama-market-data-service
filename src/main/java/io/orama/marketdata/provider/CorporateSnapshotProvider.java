package io.orama.marketdata.provider;

import io.orama.marketdata.provider.model.CorporateSnapshot;
import io.orama.marketdata.reference.Exchange;

public interface CorporateSnapshotProvider {
    /** Returns a snapshot whose provider symbol and exchange have been verified for the requested listing. */
    CorporateSnapshot fetchSnapshot(String ticker, Exchange exchange);
}
