package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.common.FinancialPeriodType;
import io.orama.marketdata.provider.model.FinancialStatement;
import io.orama.marketdata.provider.yahoo.YahooClient;
import io.orama.marketdata.provider.yahoo.YahooResponseMapper;
import io.orama.marketdata.provider.yahoo.timeseries.Timeseries;
import io.orama.marketdata.provider.yahoo.timeseries.YahooTimeseriesResponse;
import io.orama.marketdata.reference.Exchange;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static java.util.stream.Collectors.toMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD;

@SpringBootTest(webEnvironment = NONE, properties = {
    "spring.datasource.url=jdbc:tc:postgresql:19.0:///financials_job",
    "spring.datasource.username=",
    "spring.datasource.password=",
    "orama.universe.enabled=false",
    "orama.universe.provider=EODHD",
    "orama.providers.eodhd.token=",
    "orama.security-master.snapshot.cron=-",
    "orama.security-master.statement.cron=-",
    "orama.security-master.statement.batch-size=1"
})
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)
class CorporateFinancialsRefreshJobTest {

    private static final LocalDate ANNUAL_REPORT_DATE = LocalDate.of(2025, 12, 31);
    private static final BigDecimal REPORTED_REVENUE = new BigDecimal("125.50");

    @MockitoBean
    private YahooClient yahoo;

    @Test
    void rollsBackFinancialWritesAndTaskCompletionWhenCommitFails(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        rejectCompletionAtCommit(jdbc);
        stubAnnualIncome("TEST");

        job.execute();

        // The job handles the failure internally. Confirm that the injected commit failure was reached.
        assertThat(output.getAll()).contains("test rejected financials completion at commit");
        assertThat(jdbc.sql("select id from financial_report where corporate_id = :corporateId")
            .param("corporateId", corporateId).query(Long.class).list()).isEmpty();

        var task = readTask(jdbc, corporateId);
        assertThat(task.get("last_attempted_at")).isNotNull();
        assertThat(task.get("last_success_at")).isNull();
        assertThat(task.get("lease_until")).isNull();
    }

    @Test
    void discardsFetchedStatementsWhenListingIdentityChangesAndReturnsDuringTheFetch(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class))).thenAnswer(_ -> {
            jdbc.sql("update universe_listing set isin = 'US0000000028' where ticker = 'TEST'").update();
            jdbc.sql("update universe_listing set isin = 'US0000000010' where ticker = 'TEST'").update();
            return List.of(incomeStatement(ANNUAL_REPORT_DATE, FinancialPeriodType.Y, REPORTED_REVENUE));
        });

        job.execute();

        assertThat(output.getAll()).contains("Financial statement source listing changed");
        assertThat(jdbc.sql("select count(*) from financial_report").query(Long.class).single()).isZero();
        assertThat(readTask(jdbc, corporateId))
            .containsEntry("last_success_at", null)
            .containsEntry("lease_until", null);
    }

    @Test
    void waitsForTheRetryBeforeReclaimingTaskAfterRollback(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        rejectCompletionAtCommit(jdbc);
        stubAnnualIncome("TEST");

        job.execute();

        var failedTask = readTask(jdbc, corporateId);
        assertThat(failedTask).containsEntry("claim_version", 1L).containsEntry("last_success_at", null);

        jdbc.sql("drop trigger reject_financials_completion_at_commit on corporate_financials_task").update();
        job.execute();
        assertThat(readTask(jdbc, corporateId)).isEqualTo(failedTask);
        makeStatementDue(jdbc, corporateId);
        job.execute();

        var completedTask = readTask(jdbc, corporateId);
        assertThat(completedTask).containsEntry("claim_version", 2L).containsEntry("lease_until", null);
        assertThat(completedTask.get("last_success_at")).isNotNull();
        var revenue = jdbc.sql("""
            select income.revenue
            from financial_report report
            left join income_statement income on income.financial_report_id = report.id
            where report.corporate_id = :corporateId
            """).param("corporateId", corporateId).query(BigDecimal.class).single();
        assertThat(revenue).isEqualByComparingTo(REPORTED_REVENUE);
    }

    @Test
    void partialStatementUpdatesReportedFieldAndPreservesStoredValues(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        var priorNetDebt = new BigDecimal("-20.00");
        var reportId = jdbc.sql("""
            with prior_report as (
                insert into financial_report (corporate_id, report_date, fiscal_year, period_type, currency)
                values (:corporateId, :reportDate, :fiscalYear, 'Y', 'USD')
                returning id
            ), prior_income as (
                insert into income_statement (financial_report_id, revenue)
                select id, :revenue from prior_report
            )
            insert into balance_sheet (financial_report_id, current_assets, net_debt)
            select id, 100.00, :netDebt from prior_report
            returning financial_report_id
            """)
            .param("corporateId", corporateId).param("reportDate", ANNUAL_REPORT_DATE)
            .param("fiscalYear", ANNUAL_REPORT_DATE.getYear())
            .param("revenue", REPORTED_REVENUE).param("netDebt", priorNetDebt)
            .query(Long.class).single();
        var revisedAssets = new BigDecimal("135.25");
        var balanceSheet = new FinancialStatement.BalanceSheetSt(
            revisedAssets, null, null, null, null, null, null, null, null, null, null, null, null
        );
        var period = new FinancialStatement.Period(ANNUAL_REPORT_DATE, FinancialPeriodType.Y);
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class)))
            .thenReturn(List.of(new FinancialStatement(period, "USD", null, balanceSheet, null)));

        job.execute();

        var refreshed = jdbc.sql("""
            select report.id, balance.current_assets, balance.net_debt, income.revenue
            from financial_report report
            join balance_sheet balance on balance.financial_report_id = report.id
            join income_statement income on income.financial_report_id = report.id
            where report.corporate_id = :corporateId
            """).param("corporateId", corporateId).query().singleRow();
        assertThat(refreshed).containsEntry("id", reportId);
        assertThat((BigDecimal) refreshed.get("current_assets")).isEqualByComparingTo(revisedAssets);
        assertThat((BigDecimal) refreshed.get("net_debt")).isEqualByComparingTo(priorNetDebt);
        assertThat((BigDecimal) refreshed.get("revenue")).isEqualByComparingTo(REPORTED_REVENUE);
        assertThat(readTask(jdbc, corporateId).get("last_success_at")).isNotNull();
    }

    @Test
    void storesNegativeFreeCashFlowAsTheOnlyReportedFinancialValue(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        var freeCashFlow = new BigDecimal("-3500000.25");
        var period = new FinancialStatement.Period(ANNUAL_REPORT_DATE, FinancialPeriodType.Y);
        var cashFlow = new FinancialStatement.CashFlowSt(null, null, null, null, freeCashFlow);
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class)))
            .thenReturn(List.of(new FinancialStatement(period, "USD", null, null, cashFlow)));

        job.execute();

        var report = jdbc.sql("""
            select report.currency, cash_flow.free_cash_flow, cash_flow.capex,
                   income.id as income_id, balance.id as balance_id
            from financial_report report
            join cash_flow_statement cash_flow on cash_flow.financial_report_id = report.id
            left join income_statement income on income.financial_report_id = report.id
            left join balance_sheet balance on balance.financial_report_id = report.id
            where report.corporate_id = :corporateId and report.report_date = :reportDate and report.period_type = 'Y'
            """).param("corporateId", corporateId).param("reportDate", ANNUAL_REPORT_DATE).query().singleRow();
        assertThat(report).containsEntry("currency", "USD")
            .containsEntry("capex", null)
            .containsEntry("income_id", null)
            .containsEntry("balance_id", null);
        assertThat((BigDecimal) report.get("free_cash_flow")).isEqualByComparingTo(freeCashFlow);

        var task = readTask(jdbc, corporateId);
        assertThat(task).containsEntry("lease_until", null);
        assertThat(task.get("last_success_at")).isNotNull();
    }

    @Test
    void storesBalanceSheetWhoseOnlyReportedValueIsZero(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        var period = new FinancialStatement.Period(ANNUAL_REPORT_DATE, FinancialPeriodType.Y);
        var balanceSheet = new FinancialStatement.BalanceSheetSt(
            null, null, null, null, BigDecimal.ZERO, null, null, null, null, null, null, null, null
        );
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class)))
            .thenReturn(List.of(new FinancialStatement(period, "USD", null, balanceSheet, null)));

        job.execute();

        var stored = jdbc.sql("""
            select report.currency, balance.cash_and_equivalents, balance.total_assets
            from financial_report report
            join balance_sheet balance on balance.financial_report_id = report.id
            where report.corporate_id = :corporateId and report.report_date = :reportDate and report.period_type = 'Y'
            """).param("corporateId", corporateId).param("reportDate", ANNUAL_REPORT_DATE).query().singleRow();
        assertThat(stored).containsEntry("currency", "USD").containsEntry("total_assets", null);
        assertThat((BigDecimal) stored.get("cash_and_equivalents")).isZero();
        assertThat(readTask(jdbc, corporateId).get("last_success_at")).isNotNull();
    }

    @Test
    void currencyConflictPreservesExistingReportAndRejectsTheWholeBatch(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        stubAnnualIncome("TEST");
        job.execute();

        var original = readSingleIncomeReport(jdbc, corporateId);
        assertThat(original).containsEntry("currency", "USD");
        assertThat((BigDecimal) original.get("revenue")).isEqualByComparingTo(REPORTED_REVENUE);
        var previousSuccess = readTask(jdbc, corporateId).get("last_success_at");
        assertThat(previousSuccess).isNotNull();

        var income = new FinancialStatement.IncomeSt(
            new BigDecimal("200.00"), null, null, null, null, null, null, null, null, null, null, null
        );
        var newPeriod = new FinancialStatement.Period(ANNUAL_REPORT_DATE.minusYears(1), FinancialPeriodType.Y);
        var existingPeriod = new FinancialStatement.Period(ANNUAL_REPORT_DATE, FinancialPeriodType.Y);
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class))).thenReturn(List.of(
            new FinancialStatement(newPeriod, "USD", income, null, null),
            new FinancialStatement(existingPeriod, "EUR", income, null, null)
        ));

        makeStatementDue(jdbc, corporateId);
        job.execute();

        assertThat(output.getAll()).contains("Currency conflict:");
        assertThat(readSingleIncomeReport(jdbc, corporateId)).isEqualTo(original);
        assertThat(readTask(jdbc, corporateId))
            .containsEntry("claim_version", 2L)
            .containsEntry("last_success_at", previousSuccess)
            .containsEntry("lease_until", null);
    }

    @Test
    void rejectsDuplicatePeriodsBeforeWritingAnyReport(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc,
        CapturedOutput output
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        // An attempted insert must fail with a different error, even if its transaction would roll back.
        jdbc.sql("""
            alter table financial_report add constraint test_reject_financial_report_insert check (false)
            """).update();
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class))).thenReturn(List.of(
            incomeStatement(ANNUAL_REPORT_DATE.minusYears(1), FinancialPeriodType.Y, new BigDecimal("110.00")),
            incomeStatement(ANNUAL_REPORT_DATE, FinancialPeriodType.Y, REPORTED_REVENUE),
            incomeStatement(ANNUAL_REPORT_DATE, FinancialPeriodType.Y, new BigDecimal("135.25"))
        ));

        job.execute();

        assertThat(output.getAll()).contains("Duplicate financial statement for period")
            .doesNotContain("violates check constraint \"test_reject_financial_report_insert\"");
        assertThat(jdbc.sql("select id from financial_report where corporate_id = :corporateId")
            .param("corporateId", corporateId).query(Long.class).list()).isEmpty();
        assertThat(readTask(jdbc, corporateId)).containsEntry("claim_version", 1L)
            .containsEntry("last_success_at", null)
            .containsEntry("lease_until", null);
    }

    @Test
    void persistsAnnualAndQuarterlyIncomeIndependentlyForTheSameReportingDate(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        var quarterlyRevenue = new BigDecimal("30.00");
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class))).thenReturn(List.of(
            incomeStatement(ANNUAL_REPORT_DATE, FinancialPeriodType.Y, REPORTED_REVENUE),
            incomeStatement(ANNUAL_REPORT_DATE, FinancialPeriodType.Q, quarterlyRevenue)
        ));

        job.execute();

        assertRevenueByPeriod(jdbc, corporateId, REPORTED_REVENUE, quarterlyRevenue);

        var correctedQuarterlyRevenue = new BigDecimal("32.50");
        when(yahoo.fetchStatements(eq("TEST"), any(Exchange.class))).thenReturn(List.of(
            incomeStatement(ANNUAL_REPORT_DATE, FinancialPeriodType.Q, correctedQuarterlyRevenue)
        ));

        job.execute();
        assertRevenueByPeriod(jdbc, corporateId, REPORTED_REVENUE, quarterlyRevenue);
        makeStatementDue(jdbc, corporateId);
        job.execute();

        assertRevenueByPeriod(jdbc, corporateId, REPORTED_REVENUE, correctedQuarterlyRevenue);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void fallsBackWhenMostRecentlyQuotedListingHasNoFinancialValues(
        boolean emptyProviderResult,
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        addQuotedListing(jdbc, corporateId, "RECENT", "XTSE", "CAD", 1);

        var period = new FinancialStatement.Period(ANNUAL_REPORT_DATE, FinancialPeriodType.Y);
        var emptyIncome = new FinancialStatement.IncomeSt(
            null, null, null, null, null, null, null, null, null, null, null, null
        );
        when(yahoo.fetchStatements(eq("RECENT"), any(Exchange.class)))
            .thenAnswer(_ -> emptyProviderResult
                ? YahooResponseMapper.toFinancials("RECENT", new YahooTimeseriesResponse(new Timeseries(List.of(), null)))
                : List.of(new FinancialStatement(period, "USD", emptyIncome, null, null)));
        stubAnnualIncome("TEST");

        job.execute();

        var requests = inOrder(yahoo);
        requests.verify(yahoo).fetchStatements(eq("RECENT"), any(Exchange.class));
        requests.verify(yahoo).fetchStatements(eq("TEST"), any(Exchange.class));
        requests.verifyNoMoreInteractions();
        var report = readSingleIncomeReport(jdbc, corporateId);
        assertThat(report).containsEntry("currency", "USD");
        assertThat((BigDecimal) report.get("revenue")).isEqualByComparingTo(REPORTED_REVENUE);
        assertThat(readTask(jdbc, corporateId).get("last_success_at")).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 503})
    void retriesProviderFailureWithoutTryingAnotherListing(
        int status,
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        addQuotedListing(jdbc, corporateId, "RECENT", "XTSE", "CAD", 1);
        when(yahoo.fetchStatements(eq("RECENT"), any(Exchange.class)))
            .thenThrow(new RestClientResponseException("Provider failure", HttpStatusCode.valueOf(status), "", null, null, null));

        job.execute();

        verify(yahoo, times(1)).fetchStatements(anyString(), any(Exchange.class));
        assertThat(readTask(jdbc, corporateId)).containsEntry("claim_version", 1L)
            .containsEntry("last_success_at", null)
            .containsEntry("lease_until", null);
        assertThat(jdbc.sql("""
            select next_run_at > last_attempted_at from corporate_financials_task where corporate_id = :corporateId
            """).param("corporateId", corporateId).query(Boolean.class).single()).isTrue();
    }

    @Test
    void stopsAfterThreeUnusableListingsEvenWhenFourthHasFinancialData(
        @Autowired CorporateFinancialsRefreshJob job,
        @Autowired JdbcClient jdbc
    ) {
        long corporateId = enqueueQuotedIssuer(jdbc);
        addQuotedListing(jdbc, corporateId, "SECOND", "XTSE", "CAD", -1);
        addQuotedListing(jdbc, corporateId, "THIRD", "XLON", "GBP", -2);
        addQuotedListing(jdbc, corporateId, "FOURTH", "XPAR", "EUR", -3);
        when(yahoo.fetchStatements(anyString(), any(Exchange.class))).thenReturn(List.of());
        stubAnnualIncome("FOURTH");

        job.execute();

        var tickers = ArgumentCaptor.forClass(String.class);
        verify(yahoo, times(3)).fetchStatements(tickers.capture(), any(Exchange.class));
        assertThat(tickers.getAllValues()).containsExactly("TEST", "SECOND", "THIRD");
        assertThat(jdbc.sql("select id from financial_report where corporate_id = :corporateId")
            .param("corporateId", corporateId).query(Long.class).list()).isEmpty();
        assertThat(readTask(jdbc, corporateId)).containsEntry("claim_version", 1L)
            .containsEntry("last_success_at", null)
            .containsEntry("lease_until", null);
    }

    private static Map<String, Object> readSingleIncomeReport(JdbcClient jdbc, long corporateId) {
        return jdbc.sql("""
            select report.id, report.report_date, report.period_type, report.currency, income.revenue
            from financial_report report
            left join income_statement income on income.financial_report_id = report.id
            where report.corporate_id = :corporateId
            """).param("corporateId", corporateId).query().singleRow();
    }

    private void stubAnnualIncome(String ticker) {
        when(yahoo.fetchStatements(eq(ticker), any(Exchange.class)))
            .thenReturn(List.of(incomeStatement(ANNUAL_REPORT_DATE, FinancialPeriodType.Y, REPORTED_REVENUE)));
    }

    private static FinancialStatement incomeStatement(LocalDate reportDate, FinancialPeriodType type, BigDecimal revenue) {
        var income = new FinancialStatement.IncomeSt(
            revenue, null, null, null, null, null, null, null, null, null, null, null
        );
        var period = new FinancialStatement.Period(reportDate, type);
        return new FinancialStatement(period, "USD", income, null, null);
    }

    private static void assertRevenueByPeriod(
        JdbcClient jdbc, long corporateId, BigDecimal annualRevenue, BigDecimal quarterlyRevenue
    ) {
        var revenueByPeriod = jdbc.sql("""
            select report.period_type, income.revenue
            from financial_report report
            join income_statement income on income.financial_report_id = report.id
            where report.corporate_id = :corporateId and report.report_date = :reportDate
            """).param("corporateId", corporateId).param("reportDate", ANNUAL_REPORT_DATE)
            .query((rs, _) -> Map.entry(FinancialPeriodType.valueOf(rs.getString("period_type")), rs.getBigDecimal("revenue")))
            .list().stream().collect(toMap(Map.Entry::getKey, Map.Entry::getValue));
        assertThat(revenueByPeriod).containsOnlyKeys(FinancialPeriodType.Y, FinancialPeriodType.Q);
        assertThat(revenueByPeriod.get(FinancialPeriodType.Y)).isEqualByComparingTo(annualRevenue);
        assertThat(revenueByPeriod.get(FinancialPeriodType.Q)).isEqualByComparingTo(quarterlyRevenue);
    }

    private static Map<String, Object> readTask(JdbcClient jdbc, long corporateId) {
        return jdbc.sql("""
            select claim_version, last_attempted_at, last_success_at, lease_until
            from corporate_financials_task
            where corporate_id = :corporateId
            """).param("corporateId", corporateId).query().singleRow();
    }

    private static void makeStatementDue(JdbcClient jdbc, long corporateId) {
        jdbc.sql("update corporate_financials_task set next_run_at = statement_timestamp() where corporate_id = :corporateId")
            .param("corporateId", corporateId).update();
    }

    private static long enqueueQuotedIssuer(JdbcClient jdbc) {
        return jdbc.sql("""
            with issuer as (
                insert into corporate (name, cik) values ('Test Issuer', '0000000001')
                returning id
            ), security as (
                insert into instrument (corporate_id, isin) select id, 'US0000000010' from issuer
                returning id, isin
            ), nyse_listing as (
                insert into listing (instrument_id, exchange_id, ticker, trading_currency)
                select security.id, exchange.id, 'TEST', 'USD'
                from security cross join exchange where exchange.mic = 'XNYS'
                returning id, exchange_id, ticker, trading_currency
            ), active_listing as (
                insert into universe_listing (exchange_id, ticker, isin, currency)
                select exchange_id, ticker, security.isin, trading_currency from nyse_listing cross join security
            ), quoted_listing as (
                insert into quote (listing_id, as_of_ts, price)
                select id, timestamptz '2026-01-02 15:00:00+00', 10.25 from nyse_listing
            )
            insert into corporate_financials_task (corporate_id) select id from issuer
            returning corporate_id
            """).query(Long.class).single();
    }

    private static void addQuotedListing(
        JdbcClient jdbc, long corporateId, String ticker, String mic, String currency, int quoteOffsetSeconds
    ) {
        int inserted = jdbc.sql("""
            with alternate_listing as (
                insert into listing (instrument_id, exchange_id, ticker, trading_currency)
                select instrument.id, exchange.id, :ticker, :currency
                from instrument cross join exchange
                where instrument.corporate_id = :corporateId and exchange.mic = :mic
                  and exists (
                      select 1 from exchange_identifier identifier
                      join provider on provider.id = identifier.provider_id
                      where identifier.exchange_id = exchange.id and provider.code = 'YAHOO'
                  )
                returning id, exchange_id, ticker, trading_currency, instrument_id
            ), active_listing as (
                insert into universe_listing (exchange_id, ticker, isin, currency)
                select exchange_id, ticker, instrument.isin, trading_currency from alternate_listing
                join instrument on instrument.id = alternate_listing.instrument_id
            )
            insert into quote (listing_id, as_of_ts, price, created_at)
            select alternate_listing.id, latest.as_of_ts + (:offset * interval '1 second'), 14.25,
                   latest.created_at + (:offset * interval '1 second')
            from alternate_listing
            cross join (select as_of_ts, created_at from quote order by created_at desc limit 1) latest
            """)
            .param("corporateId", corporateId).param("ticker", ticker).param("mic", mic)
            .param("currency", currency).param("offset", quoteOffsetSeconds).update();
        assertThat(inserted).isEqualTo(1);
    }

    private static void rejectCompletionAtCommit(JdbcClient jdbc) {
        jdbc.sql("""
            create function reject_financials_completion() returns trigger language plpgsql as $$
            begin
                if not exists (
                    select 1 from financial_report report
                    join income_statement income on income.financial_report_id = report.id
                    where report.corporate_id = new.corporate_id and income.revenue = 125.50
                ) then
                    raise exception 'test expected an income statement before task completion committed';
                end if;
                raise exception 'test rejected financials completion at commit';
            end;
            $$
            """).update();
        jdbc.sql("""
            create constraint trigger reject_financials_completion_at_commit
            after update on corporate_financials_task
            deferrable initially deferred
            for each row when (new.last_success_at is not null)
            execute function reject_financials_completion()
            """).update();
    }
}
