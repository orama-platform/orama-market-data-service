package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.financials.CashFlowStatement;
import io.orama.marketdata.provider.model.FinancialStatement.CashFlowSt;
import lombok.experimental.UtilityClass;

import static io.orama.marketdata.common.persistence.EntityUtils.updateIfPresent;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;

@UtilityClass
public final class CashFlowStatementMapper {

    public static void apply(CashFlowStatement target, CashFlowSt source) {
        nonNull(source, "source");
        nonNull(target, "target");

        updateIfPresent(source.stockIssuance(), target::updateStockIssuance);
        updateIfPresent(source.dividendsPaid(), target::updateCashDividendsPaid);
        updateIfPresent(source.operatingCashFlow(), target::updateOperatingCashFlow);
        updateIfPresent(source.capex(), target::updateCapex);
        updateIfPresent(source.freeCashFlow(), target::updateFreeCashFlow);
    }

}

