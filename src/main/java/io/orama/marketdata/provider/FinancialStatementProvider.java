package io.orama.marketdata.provider;

import io.orama.marketdata.provider.model.FinancialStatement;
import io.orama.marketdata.reference.Exchange;

import java.util.List;

public interface FinancialStatementProvider {
    /** Returns an empty list when the provider successfully reports no statements for the listing. */
    List<FinancialStatement> fetchStatements(String ticker, Exchange exchange);
}
