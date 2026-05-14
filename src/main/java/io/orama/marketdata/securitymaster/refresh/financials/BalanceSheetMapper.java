package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.data.dto.FinancialStatement.BalanceSheetSt;
import io.orama.marketdata.financials.balancesheet.BalanceSheet;
import lombok.experimental.UtilityClass;

import static io.orama.marketdata.common.persistence.EntityUtils.updateIfPresent;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;

@UtilityClass
public final class BalanceSheetMapper {

    public static void apply(BalanceSheet target, BalanceSheetSt source) {
        nonNull(target, "target");
        nonNull(source, "source");

        updateIfPresent(source.currentAssets(), target::updateCurrentAssets);
        updateIfPresent(source.totalAssets(), target::updateTotalAssets);
        updateIfPresent(source.currentLiabilities(), target::updateCurrentLiabilities);
        updateIfPresent(source.totalLiabilities(), target::updateTotalLiabilities);
        updateIfPresent(source.cashAndEquivalents(), target::updateCashAndEquivalents);
        updateIfPresent(source.inventory(), target::updateInventory);
        updateIfPresent(source.accountsReceivable(), target::updateAccountsReceivable);
        updateIfPresent(source.accountsPayable(), target::updateAccountsPayable);
        updateIfPresent(source.currentDebt(), target::updateCurrentDebt);
        updateIfPresent(source.longTermDebt(), target::updateLongTermDebt);
        updateIfPresent(source.netDebt(), target::updateNetDebt);
        updateIfPresent(source.totalDebt(), target::updateTotalDebt);
        updateIfPresent(source.stockHoldersEquity(), target::updateStockholdersEquity);
    }

}
