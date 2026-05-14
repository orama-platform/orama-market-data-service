package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.data.dto.FinancialStatement.IncomeSt;
import io.orama.marketdata.financials.income.IncomeStatement;
import lombok.experimental.UtilityClass;

import java.util.Objects;

import static io.orama.marketdata.common.persistence.EntityUtils.updateIfPresent;

@UtilityClass
public final class IncomeStatementMapper {

    public static void apply(IncomeStatement target, IncomeSt source) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(source, "source");

        updateIfPresent(source.totalRevenue(), target::updateRevenue);
        updateIfPresent(source.costOfRevenue(), target::updateCostOfRevenue);
        updateIfPresent(source.grossProfit(), target::updateGrossProfit);
        updateIfPresent(source.operatingExpense(), target::updateOperatingExpenses);
        updateIfPresent(source.ebit(), target::updateEbit);
        updateIfPresent(source.ebitda(), target::updateEbitda);
        updateIfPresent(source.pretaxIncome(), target::updatePretaxIncome);
        updateIfPresent(source.interestIncome(), target::updateInterestIncome);
        updateIfPresent(source.interestExpense(), target::updateInterestExpenses);
        updateIfPresent(source.taxProvision(), target::updateTaxProvision);
        updateIfPresent(source.netIncome(), target::updateNetIncome);
        updateIfPresent(source.dilutedEPS(), target::updateDilutedEps);
    }

}
