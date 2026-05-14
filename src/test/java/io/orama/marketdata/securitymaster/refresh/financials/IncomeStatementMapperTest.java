package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.data.dto.FinancialStatement.IncomeSt;
import io.orama.marketdata.financials.FinancialReport;
import io.orama.marketdata.financials.income.IncomeStatement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class IncomeStatementMapperTest {

    @Test
    void reportedZeroInterestExpenseReplacesPriorExpenseAndPreservesUnreportedIncome() {
        var priorIncome = new BigDecimal("18.50");
        var statement = IncomeStatement.builder(mock(FinancialReport.class))
            .interestIncome(priorIncome)
            .interestExpenses(new BigDecimal("42.75"))
            .build();
        var correction = new IncomeSt(
            null, null, null, null, null, null, null,
            null, BigDecimal.ZERO, null, null, null
        );

        IncomeStatementMapper.apply(statement, correction);

        assertThat(statement.getInterestIncome()).isEqualByComparingTo(priorIncome);
        assertThat(statement.getInterestExpenses()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
