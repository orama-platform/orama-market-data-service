package io.orama.marketdata.provider.yahoo;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static java.util.function.Function.identity;

public enum YahooField {

    ANNUAL_TOTAL_REVENUE("annualTotalRevenue"),
    ANNUAL_COST_OF_REVENUE("annualCostOfRevenue"),
    ANNUAL_OPERATING_EXPENSES("annualOperatingExpense"),
    ANNUAL_EBIT("annualEBIT"),
    ANNUAL_EBITDA("annualEBITDA"),
    ANNUAL_INTEREST_EXPENSES("annualInterestExpense"),
    ANNUAL_INTEREST_INCOME("annualInterestIncome"),
    ANNUAL_PRETAX_INCOME("annualPretaxIncome"),
    ANNUAL_TAX_PROVISION("annualTaxProvision"),
    ANNUAL_NET_INCOME("annualNetIncome"),
    ANNUAL_DILUTED_EPS("annualDilutedEPS"),
    ANNUAL_TOTAL_ASSETS("annualTotalAssets"),
    ANNUAL_TOTAL_LIABILITIES("annualTotalLiabilitiesNetMinorityInterest"),
    ANNUAL_CURRENT_ASSETS("annualCurrentAssets"),
    ANNUAL_CURRENT_LIABILITIES("annualCurrentLiabilities"),
    ANNUAL_CASH_AND_EQUIVALENTS("annualCashAndCashEquivalents"),
    ANNUAL_INVENTORY("annualInventory"),
    ANNUAL_TOTAL_DEBT("annualTotalDebt"),
    ANNUAL_NET_DEBT("annualNetDebt"),
    ANNUAL_LONG_TERM_DEBT("annualLongTermDebt"),
    ANNUAL_STOCKHOLDERS_EQUITY("annualStockholdersEquity"),
    ANNUAL_OPERATING_CASH_FLOW("annualOperatingCashFlow"),
    ANNUAL_CAPEX("annualCapitalExpenditure"),
    ANNUAL_FREE_CASH_FLOW("annualFreeCashFlow"),
    ANNUAL_ENTERPRISE_VALUE("annualEnterpriseValue"),
    ANNUAL_ACCOUNTS_RECEIVABLE("annualAccountsReceivable"),
    ANNUAL_ACCOUNTS_PAYABLE("annualAccountsPayable"),
    ANNUAL_GROSS_PROFIT("annualGrossProfit"),
    ANNUAL_CURRENT_DEBT("annualCurrentDebt"),
    ANNUAL_STOCK_ISSUANCE("annualIssuanceOfCapitalStock"),
    ANNUAL_CASH_DIVIDENDS_PAID("annualCashDividendsPaid");

    private static final Map<String, YahooField> FIELDS = Arrays.stream(values())
        .collect(Collectors.toUnmodifiableMap(x -> x.field, identity()));

    private final String field;

    YahooField(String field) {
        this.field = field;
    }

    public String value() {
        return field;
    }

    public static String fields() {
        return String.join(",", FIELDS.keySet());
    }

    public static YahooField of(String field) {
        return FIELDS.get(field);
    }

}
