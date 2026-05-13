package io.orama.marketdata.data;

import io.orama.marketdata.data.dto.FinancialStatement;
import io.orama.marketdata.exchange.Exchange;

import java.util.List;

public interface FinancialStatementProvider {
    /** Returns an empty list when the provider successfully reports no statements for the listing. */
    List<FinancialStatement> fetchStatements(String ticker, Exchange exchange);
}
