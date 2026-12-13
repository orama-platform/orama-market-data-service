package io.orama.marketdata.provider.yahoo;

import io.orama.marketdata.common.FinancialPeriodType;
import io.orama.marketdata.provider.model.CorporateSnapshot;
import io.orama.marketdata.provider.model.FinancialStatement;
import io.orama.marketdata.provider.yahoo.quotesummary.YahooQuoteSummaryResponse;
import io.orama.marketdata.provider.yahoo.quotesummary.YahooValue;
import io.orama.marketdata.provider.yahoo.timeseries.TimeseriesResult;
import io.orama.marketdata.provider.yahoo.timeseries.YahooTimeseriesResponse;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_ACCOUNTS_PAYABLE;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_ACCOUNTS_RECEIVABLE;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_CAPEX;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_CASH_AND_EQUIVALENTS;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_CASH_DIVIDENDS_PAID;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_COST_OF_REVENUE;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_CURRENT_ASSETS;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_CURRENT_DEBT;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_CURRENT_LIABILITIES;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_DILUTED_EPS;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_EBIT;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_EBITDA;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_FREE_CASH_FLOW;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_GROSS_PROFIT;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_INTEREST_EXPENSES;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_INTEREST_INCOME;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_INVENTORY;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_LONG_TERM_DEBT;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_NET_DEBT;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_NET_INCOME;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_OPERATING_CASH_FLOW;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_OPERATING_EXPENSES;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_PRETAX_INCOME;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_STOCKHOLDERS_EQUITY;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_STOCK_ISSUANCE;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_TAX_PROVISION;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_TOTAL_ASSETS;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_TOTAL_DEBT;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_TOTAL_LIABILITIES;
import static io.orama.marketdata.provider.yahoo.YahooField.ANNUAL_TOTAL_REVENUE;

@UtilityClass
public class YahooResponseMapper {

    public static CorporateSnapshot toSnapshot(String ticker, List<String> exchangeCodes, YahooQuoteSummaryResponse response) {
        if (isEmptyResponse(response))
            throw new YahooException("No quote summary found for %s".formatted(ticker));

        var result = response.quoteSummary().result().getFirst();

        var priceModule = result.price();
        if (priceModule == null)
            throw new YahooException("Missing price module for " + ticker);

        if (!ticker.equals(priceModule.symbol()))
            throw new YahooException("Unexpected Yahoo symbol for %s: %s".formatted(ticker, priceModule.symbol()));

        String exchangeCode = priceModule.exchange();
        if (StringUtils.isBlank(exchangeCode) || !exchangeCodes.contains(exchangeCode))
            throw new YahooException("Unexpected Yahoo exchange for %s: %s (expected one of %s)"
                .formatted(ticker, exchangeCode, exchangeCodes));

        String currency = StringUtils.stripToNull(priceModule.currency());
        if (currency == null)
            throw new YahooException("Missing trading currency for " + ticker);

        final BigDecimal price = raw(priceModule.regularMarketPrice());
        if (price == null)
            throw new YahooException("Missing price for " + ticker);

        final Long marketTime = priceModule.regularMarketTime();
        if (marketTime == null)
            throw new YahooException("Missing regularMarketTime for " + ticker);

        var profileModule = result.summaryProfile();
        var detailModule = result.summaryDetail();
        var statsModule = result.defaultKeyStatistics();


        var profile = new CorporateSnapshot.Profile(
            priceModule.shortName(),
            profileModule == null ? null : profileModule.country(),
            profileModule == null ? null : profileModule.industry(),
            profileModule == null ? null : profileModule.sector()
        );

        var listing = new CorporateSnapshot.Listing(
            YahooUtils.currencyCode(currency),
            priceModule.exchangeName()
        );

        final Instant quoteAsOf = Instant.ofEpochSecond(marketTime);
        var quote = new CorporateSnapshot.Quote(
            price,
            detailModule == null ? null : raw(detailModule.dayLow()),
            detailModule == null ? null : raw(detailModule.dayHigh()),
            detailModule == null ? null : raw(detailModule.fiftyTwoWeekLow()),
            detailModule == null ? null : raw(detailModule.fiftyTwoWeekHigh()),
            decimal(raw(priceModule.regularMarketChangePercent())),
            detailModule == null ? null : raw(detailModule.volume()),
            quoteAsOf
        );

        var dividend = detailModule == null ? null : new CorporateSnapshot.Dividend(
            raw(detailModule.dividendRate()),
            decimal(raw(detailModule.dividendYield())),
            date(raw(detailModule.exDividendDate())),
            decimal(raw(detailModule.payoutRatio())),
            raw(detailModule.fiveYearAvgDividendYield())
        );

        Long shares = statsModule == null ? null : raw(statsModule.sharesOutstanding());
        var valuation = new CorporateSnapshot.Valuation(
            detailModule == null ? null : raw(detailModule.trailingPE()),
            statsModule == null ? null : raw(statsModule.enterpriseValue()),
            shares,
            statsModule == null ? null : decimal(raw(statsModule.trailingEps())),
            shares == null ? null : price.multiply(BigDecimal.valueOf(shares))
        );

        return new CorporateSnapshot(
            Instant.now(),
            profile,
            listing,
            quote,
            dividend,
            valuation
        );

    }

    private boolean isEmptyResponse(YahooQuoteSummaryResponse response) {
        if (response == null || response.quoteSummary() == null)
            return true;

        var summary = response.quoteSummary();
        if (CollectionUtils.isEmpty(summary.result()))
            return true;

        var result = summary.result().getFirst();
        return result.summaryProfile() == null
            && result.price() == null
            && result.summaryDetail() == null
            && result.defaultKeyStatistics() == null;
    }

    private static <T> T raw(YahooValue<T> value) {
        return value == null ? null : value.raw();
    }

    private static BigDecimal decimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private static LocalDate date(Long epoch) {
        return epoch == null
            ? null
            : Instant.ofEpochSecond(epoch)
            .atOffset(ZoneOffset.UTC)
            .toLocalDate();
    }

    public static List<FinancialStatement> toFinancials(String ticker, YahooTimeseriesResponse response) {
        var results = extractTimeseriesResults(ticker, response);
        for (TimeseriesResult result : results)
            validateTimeseriesSymbol(ticker, result);

        Map<PeriodKey, Accumulator> periods = new HashMap<>();

        for (TimeseriesResult result : results) {
            result.getMetrics().forEach((key, values) -> {
                YahooField metric = YahooField.of(key);
                if (metric == null) return;

                for (var point : values) {
                    var asOf = requiredText(point, "asOfDate");
                    LocalDate date = LocalDate.parse(asOf);
                    FinancialPeriodType type = FinancialPeriodType.of(requiredText(point, "periodType"));
                    String currency = requiredText(point, "currencyCode");
                    BigDecimal value = reportedValue(point);

                    PeriodKey periodKey = new PeriodKey(date, type);
                    periods.computeIfAbsent(periodKey, _ -> new Accumulator(ticker, currency, periodKey))
                        .add(metric, value, currency);
                }
            });
        }

        return periods.values()
            .stream()
            .map(Accumulator::toFinancialStatement)
            .toList();
    }

    private static List<TimeseriesResult> extractTimeseriesResults(String ticker, YahooTimeseriesResponse response) {
        if (response == null || response.timeseries() == null)
            throw new YahooException("Missing financial statements response for ticker " + ticker);

        var timeseries = response.timeseries();
        if (timeseries.error() != null)
            throw new YahooException("Provider reported a financial statements error for ticker " + ticker);
        if (timeseries.result() == null)
            throw new YahooException("Missing financial statements result for ticker " + ticker);

        return timeseries.result();
    }

    private static void validateTimeseriesSymbol(String ticker, TimeseriesResult result) {
        var meta = result == null ? null : result.getMeta();
        var symbols = meta == null ? null : meta.symbol();
        if (symbols == null || symbols.size() != 1 || StringUtils.isBlank(symbols.getFirst())
            || !symbols.getFirst().equals(ticker))
            throw new YahooException("Unexpected Yahoo financial statement symbol: expected %s, received %s"
                .formatted(ticker, symbols));
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);

        if (value == null || value.isNull() || value.stringValue().isBlank())
            throw new YahooException("Missing required field " + field);

        return value.stringValue();
    }

    private static BigDecimal reportedValue(JsonNode node) {
        JsonNode raw = node.path("reportedValue").path("raw");

        if (raw.isMissingNode() || raw.isNull()) return null;

        return raw.decimalValue();
    }

    record PeriodKey(
        LocalDate date,
        FinancialPeriodType type
    ) {
    }

    private static final class Accumulator {
        private final String ticker;
        private final String currency;
        private final PeriodKey periodKey;

        private final Map<YahooField, BigDecimal> values = new EnumMap<>(YahooField.class);

        private Accumulator(String ticker, String currency, PeriodKey periodKey) {
            this.ticker = nonNull(ticker, "ticker");
            this.currency = nonNull(currency, "currency");
            this.periodKey = nonNull(periodKey, "periodKey");
        }

        private void add(YahooField field, BigDecimal value, String incomingCurrency) {
            if (!currency.equals(incomingCurrency))
                throw new IllegalArgumentException("Conflicting reporting currencies for ticker=%s, period=%s, currency={%s,%s}"
                    .formatted(ticker, periodKey, currency, incomingCurrency));
            if (values.containsKey(field))
                throw new IllegalArgumentException("Conflicting values for ticker=%s, period=%s, values={%s,%s}"
                    .formatted(ticker, periodKey, values.get(field), value));
            values.put(field, value);
        }

        private BigDecimal outflow(YahooField field) {
            BigDecimal value = values.get(field);
            if (value == null) return null;
            if (value.signum() > 0)
                throw new IllegalStateException("Unexpected positive cash flow value: ticker=%s, period=%s, field=%s, value=%s"
                    .formatted(ticker, periodKey, currency, value));
            return value.negate();
        }

        public FinancialStatement toFinancialStatement() {
            return new FinancialStatement(
                new FinancialStatement.Period(periodKey.date(), periodKey.type()),
                currency,
                new FinancialStatement.IncomeSt(
                    values.get(ANNUAL_TOTAL_REVENUE),
                    values.get(ANNUAL_COST_OF_REVENUE),
                    values.get(ANNUAL_GROSS_PROFIT),
                    values.get(ANNUAL_OPERATING_EXPENSES),
                    values.get(ANNUAL_EBIT),
                    values.get(ANNUAL_EBITDA),
                    values.get(ANNUAL_PRETAX_INCOME),
                    values.get(ANNUAL_INTEREST_INCOME),
                    values.get(ANNUAL_INTEREST_EXPENSES),
                    values.get(ANNUAL_TAX_PROVISION),
                    values.get(ANNUAL_NET_INCOME),
                    values.get(ANNUAL_DILUTED_EPS)
                ),
                new FinancialStatement.BalanceSheetSt(
                    values.get(ANNUAL_CURRENT_ASSETS),
                    values.get(ANNUAL_TOTAL_ASSETS),
                    values.get(ANNUAL_CURRENT_LIABILITIES),
                    values.get(ANNUAL_TOTAL_LIABILITIES),
                    values.get(ANNUAL_CASH_AND_EQUIVALENTS),
                    values.get(ANNUAL_INVENTORY),
                    values.get(ANNUAL_ACCOUNTS_RECEIVABLE),
                    values.get(ANNUAL_ACCOUNTS_PAYABLE),
                    values.get(ANNUAL_CURRENT_DEBT),
                    values.get(ANNUAL_LONG_TERM_DEBT),
                    values.get(ANNUAL_NET_DEBT),
                    values.get(ANNUAL_TOTAL_DEBT),
                    values.get(ANNUAL_STOCKHOLDERS_EQUITY)
                ),
                new FinancialStatement.CashFlowSt(
                    values.get(ANNUAL_STOCK_ISSUANCE),
                    outflow(ANNUAL_CASH_DIVIDENDS_PAID),
                    values.get(ANNUAL_OPERATING_CASH_FLOW),
                    outflow(ANNUAL_CAPEX),
                    values.get(ANNUAL_FREE_CASH_FLOW)
                )
            );
        }
    }
}
