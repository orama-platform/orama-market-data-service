package io.orama.marketdata.provider.yahoo;

import io.orama.marketdata.common.FinancialPeriodType;
import io.orama.marketdata.provider.model.FinancialStatement;
import io.orama.marketdata.provider.yahoo.timeseries.Timeseries;
import io.orama.marketdata.provider.yahoo.timeseries.YahooTimeseriesResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YahooResponseMapperTest {

    @Test
    void mapsAnEmptySuccessfulTimeseriesToNoStatements() {
        var response = new YahooTimeseriesResponse(new Timeseries(List.of(), null));

        assertThat(YahooResponseMapper.toFinancials("TEST", response)).isEmpty();
    }

    @Test
    void rejectsTimeseriesWithAProviderErrorEvenIfAResultIsPresent() {
        var response = JsonMapper.builder().build().readValue("""
            {"timeseries":{"result":[{}],"error":{"code":"Service Unavailable"}}}
            """, YahooTimeseriesResponse.class);

        assertThatThrownBy(() -> YahooResponseMapper.toFinancials("TEST", response))
            .isInstanceOf(YahooException.class)
            .hasMessageContaining("Provider reported a financial statements error");
    }

    @Test
    void rejectsMissingTimeseriesResult() {
        var response = new YahooTimeseriesResponse(new Timeseries(null, null));

        assertThatThrownBy(() -> YahooResponseMapper.toFinancials("TEST", response)).isInstanceOf(YahooException.class);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        {}                                          | null
        {"meta": {}}                                | null
        {"meta": {"symbol": []}}                    | []
        {"meta": {"symbol": [""]}}                  | []
        {"meta": {"symbol": [" "]}}                 | '[ ]'
        {"meta": {"symbol": [null]}}                | [null]
        {"meta": {"symbol": ["VOD"]}}               | [VOD]
        {"meta": {"symbol": ["VOD.L", "OTHER.L"]}}  | [VOD.L, OTHER.L]
        {"meta": {"symbol": ["VOD.L", "VOD.L"]}}    | [VOD.L, VOD.L]
        """)
    void rejectsUnverifiedTimeseriesSymbol(String result, String receivedSymbols) {
        var response = JsonMapper.builder().build().readValue("""
            {"timeseries":{"result":[%s],"error":null}}
            """.formatted(result), YahooTimeseriesResponse.class);

        assertThatThrownBy(() -> YahooResponseMapper.toFinancials("VOD.L", response))
            .isInstanceOf(YahooException.class)
            .hasMessageContaining("expected VOD.L", "received " + receivedSymbols);
    }

    @Test
    void rejectsEntireResponseWhenLaterTimeseriesHasWrongSymbol() {
        var response = JsonMapper.builder().build().readValue("""
            {
              "timeseries": {
                "result": [
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualTotalRevenue"] },
                    "annualTotalRevenue": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 500000000 } }
                    ]
                  },
                  {
                    "meta": { "symbol": ["OTHER"], "type": ["annualNetIncome"] },
                    "annualNetIncome": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 15000000 } }
                    ]
                  }
                ],
                "error": null
              }
            }
            """, YahooTimeseriesResponse.class);

        assertThatThrownBy(() -> YahooResponseMapper.toFinancials("TEST", response))
            .isInstanceOf(YahooException.class)
            .hasMessageContaining("expected TEST", "received [OTHER]");
    }

    @Test
    void ignoresUnrequestedQuarterlyRevenueOnSameDateAsAnnualRevenue() {
        var response = JsonMapper.builder().build().readValue("""
            {
              "timeseries": {
                "result": [
                  {
                    "meta": { "symbol": ["TEST"], "type": ["quarterlyTotalRevenue"] },
                    "quarterlyTotalRevenue": [
                      { "asOfDate": "2025-12-31", "periodType": "3M", "currencyCode": "USD",
                        "reportedValue": { "raw": 125000000 } }
                    ]
                  },
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualTotalRevenue"] },
                    "annualTotalRevenue": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 500000000 } }
                    ]
                  }
                ],
                "error": null
              }
            }
            """, YahooTimeseriesResponse.class);

        var statements = YahooResponseMapper.toFinancials("TEST", response);

        assertThat(statements).singleElement().satisfies(statement -> {
            assertThat(statement.period()).isEqualTo(new FinancialStatement.Period(LocalDate.of(2025, 12, 31), FinancialPeriodType.Y));
            assertThat(statement.currency()).isEqualTo("USD");
            assertThat(statement.income().totalRevenue()).isEqualByComparingTo("500000000");
        });
    }

    @Test
    void makesOutflowsPositiveAndPreservesNegativeFreeCashFlow() {
        var response = JsonMapper.builder().build().readValue("""
            {
              "timeseries": {
                "result": [
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualCapitalExpenditure"] },
                    "annualCapitalExpenditure": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": -12000000 } }
                    ]
                  },
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualCashDividendsPaid"] },
                    "annualCashDividendsPaid": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": -2000000 } }
                    ]
                  },
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualFreeCashFlow"] },
                    "annualFreeCashFlow": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": -3500000 } }
                    ]
                  }
                ],
                "error": null
              }
            }
            """, YahooTimeseriesResponse.class);

        var statements = YahooResponseMapper.toFinancials("TEST", response);

        assertThat(statements).singleElement().satisfies(statement -> {
            var cashFlow = statement.cashFlow();
            assertThat(cashFlow.capex()).isEqualByComparingTo("12000000");
            assertThat(cashFlow.dividendsPaid()).isEqualByComparingTo("2000000");
            assertThat(cashFlow.freeCashFlow()).isEqualByComparingTo("-3500000");
        });
    }

    @Test
    void preservesReportedZeroAndLeavesMissingMonetaryValuesUnset() {
        var response = JsonMapper.builder().build().readValue("""
            {
              "timeseries": {
                "result": [
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualInterestExpense"] },
                    "annualInterestExpense": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 0 } }
                    ]
                  },
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualInterestIncome"] },
                    "annualInterestIncome": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": null } }
                    ]
                  },
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualNetIncome"] },
                    "annualNetIncome": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "fmt": "N/A" } }
                    ]
                  }
                ],
                "error": null
              }
            }
            """, YahooTimeseriesResponse.class);

        var statements = YahooResponseMapper.toFinancials("TEST", response);

        assertThat(statements).singleElement().satisfies(statement -> {
            var income = statement.income();
            assertThat(income.interestExpense()).isZero();
            assertThat(income.interestIncome()).isNull();
            assertThat(income.netIncome()).isNull();
        });
    }

    @Test
    void rejectsMixedReportingCurrenciesWithinOneFiscalPeriod() {
        var response = JsonMapper.builder().build().readValue("""
            {
              "timeseries": {
                "result": [
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualTotalRevenue"] },
                    "annualTotalRevenue": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 500000000 } }
                    ]
                  },
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualNetIncome"] },
                    "annualNetIncome": [
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "EUR",
                        "reportedValue": { "raw": 15000000 } }
                    ]
                  }
                ],
                "error": null
              }
            }
            """, YahooTimeseriesResponse.class);

        assertThatIllegalArgumentException()
            .isThrownBy(() -> YahooResponseMapper.toFinancials("TEST", response))
            .withMessageContaining("Conflicting reporting currencies")
            .withMessageContaining("2025-12-31")
            .withMessageContaining("USD")
            .withMessageContaining("EUR");
    }

    @Test
    void rejectsConflictingValuesForTheSameMetricAndFiscalPeriod() {
        var response = JsonMapper.builder().build().readValue("""
            {
              "timeseries": {
                "result": [
                  {
                    "meta": { "symbol": ["TEST"], "type": ["annualTotalRevenue"] },
                    "annualTotalRevenue": [
                      { "asOfDate": "2024-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 450000000 } },
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 500000000 } },
                      { "asOfDate": "2025-12-31", "periodType": "12M", "currencyCode": "USD",
                        "reportedValue": { "raw": 510000000 } }
                    ]
                  }
                ],
                "error": null
              }
            }
            """, YahooTimeseriesResponse.class);

        assertThatIllegalArgumentException()
            .isThrownBy(() -> YahooResponseMapper.toFinancials("TEST", response))
            .withMessageContaining("Conflicting values")
            .withMessageContaining("2025-12-31")
            .withMessageContaining("500000000")
            .withMessageContaining("510000000");
    }
}
