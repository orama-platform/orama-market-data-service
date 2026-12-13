package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.financials.BalanceSheet;
import io.orama.marketdata.financials.BalanceSheetRepository;
import io.orama.marketdata.financials.CashFlowStatement;
import io.orama.marketdata.financials.CashFlowStatementRepository;
import io.orama.marketdata.financials.FinancialReport;
import io.orama.marketdata.financials.FinancialReportRepository;
import io.orama.marketdata.financials.IncomeStatement;
import io.orama.marketdata.financials.IncomeStatementRepository;
import io.orama.marketdata.provider.FinancialStatementProvider;
import io.orama.marketdata.provider.ProviderRequestGuard;
import io.orama.marketdata.provider.model.FinancialStatement;
import io.orama.marketdata.reference.Currency;
import io.orama.marketdata.reference.CurrencyRepository;
import io.orama.marketdata.reference.ExchangeIdentifierRepository;
import io.orama.marketdata.securitymaster.corporate.CorporateRepository;
import io.orama.marketdata.securitymaster.listing.ListingRepository.StatementSource;
import io.orama.marketdata.securitymaster.listing.ListingRepository;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static java.lang.Math.min;

@Component("corporateRefreshFinancialsJob")
@RequiredArgsConstructor
@Slf4j
public class CorporateFinancialsRefreshJob {

    private static final int MAX_LISTING_ATTEMPTS = 3;

    private final SecurityMasterProperties props;
    private final CorporateFinancialsTaskRepository taskRepository;
    private final CorporateFinancialsLeaseHeartbeat leaseHeartBeat;
    private final FinancialStatementProvider provider;
    private final ProviderRequestGuard requestGuard;

    private final CorporateRepository corporateRepository;
    private final ListingRepository listingRepository;
    private final ExchangeIdentifierRepository exchangeIdentifierRepository;
    private final PlatformTransactionManager transactionManager;

    private final AtomicBoolean running = new AtomicBoolean();
    private final Object claimLock = new Object();
    private final BalanceSheetRepository balanceSheetRepository;
    private final CurrencyRepository currencyRepository;
    private final FinancialReportRepository financialReportRepository;
    private final IncomeStatementRepository incomeStatementRepository;
    private final CashFlowStatementRepository cashFlowStatementRepository;

    @Scheduled(cron = "${orama.security-master.statement.cron}", zone = "UTC", scheduler = "ingestionTaskScheduler")
    public void execute() {

        if (!running.compareAndSet(false, true)) {
            log.debug("Corporate financials batch is already running");
            return;
        }

        try {
            if (requestGuard.isCoolingDown(props.statement().provider()))
                return;
            var permits = new Semaphore(props.parallel());
            Set<Long> claimedTaskIds = new HashSet<>();

            try (ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int i = 0; i < props.statement().batchSize(); i++)
                    workers.execute(() -> runWorker(permits, claimedTaskIds));
            }
        } finally {
            running.set(false);
        }

    }

    private void runWorker(Semaphore permits, Set<Long> claimedTaskIds) {
        try {
            permits.acquire();
            try {
                claimNextForBatch(claimedTaskIds)
                    .ifPresent(this::processClaim);
            } finally {
                permits.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Corporate financials worker interrupted", e);
        } catch (RuntimeException e) {
            log.error("Could not fetch corporate financials", e);
        }
    }

    private Optional<CorporateFinancialsClaim> claimNextForBatch(Set<Long> claimedTaskIds) throws InterruptedException {
        synchronized (claimLock) {
            if (Thread.currentThread().isInterrupted())
                throw new InterruptedException("Interrupted before claim corporate financials work");

            var claim = taskRepository.claimNext(props.statement().leaseDuration(), claimedTaskIds);
            claim.ifPresent(value -> claimedTaskIds.add(value.taskId()));
            return claim;
        }
    }

    private void processClaim(CorporateFinancialsClaim claim) {
        try {
            refresh(claim);

            log.info("Corporate financials updated: corporateId={}, task={}", claim.corporateId(), claim.taskId());
        } catch (StaleCorporateFinancialsClaimException e) {
            log.warn(
                "Corporate financials claim lost: task={}, corporateId={}",
                claim.taskId(),
                claim.corporateId(),
                e
            );
        } catch (RuntimeException e) {
            log.error(
                "Corporate financials sync failed: task={}, corporateId={}",
                claim.taskId(),
                claim.corporateId(),
                e
            );
            scheduleRetryAfterFailure(claim, ProviderRequestGuard.retryDelay(e, props.statement().retryDelay()));
        }
    }

    private void refresh(CorporateFinancialsClaim claim) {
        try (var heartbeat = leaseHeartBeat.start(claim)) {

            List<Long> supportedExchangeIds = exchangeIdentifierRepository
                .findSupportedExchangeIdsByProvider(props.statement().provider());
            if (supportedExchangeIds.isEmpty())
                throw new IllegalStateException(
                    "No exchange mappings for financial statement provider: " + props.statement().provider()
                );

            List<StatementSource> listings = listingRepository.findQuotedStatementSources(
                claim.corporateId(),
                supportedExchangeIds,
                PageRequest.of(0, MAX_LISTING_ATTEMPTS)
            );
            if (listings.isEmpty())
                throw new IllegalStateException(
                    "No supported quoted listings for corporate id: " + claim.corporateId()
                );

            var fetched = fetchFromCandidates(listings).orElseThrow(() -> new IllegalStateException(
                "No usable balance sheets for corporate id: " + claim.corporateId()
            ));

            heartbeat.finishFetch();

            var transactions = new TransactionTemplate(transactionManager);
            transactions.setTimeout(props.statement().persistenceTimeoutSeconds());

            transactions.executeWithoutResult(_ -> {
                taskRepository.lockAndVerify(claim);
                var source = fetched.source();
                if (listingRepository.lockUnambiguousActiveUniverseListing(
                    source.getListingId(), source.getUniverseListingId()
                ).isEmpty())
                    throw new IllegalStateException("Financial statement source listing changed: " + source.getListingId());
                persistBalanceSheets(claim.corporateId(), fetched.statements());
                taskRepository.complete(claim, props.statement().refreshInterval());
            });

        }
    }

    private Optional<FetchedStatements> fetchFromCandidates(List<StatementSource> listings) {
        int attempts = min(MAX_LISTING_ATTEMPTS, listings.size());

        for (int i = 0; i < attempts; i++) {
            var listing = listings.get(i);
            var statements = requestGuard.fetch(props.statement().provider(),
                () -> provider.fetchStatements(listing.getTicker(), listing.getExchange()));

            if (statements.stream().anyMatch(CorporateFinancialsRefreshJob::hasFinancialData))
                return Optional.of(new FetchedStatements(listing, List.copyOf(statements)));
        }

        return Optional.empty();
    }

    private record FetchedStatements(StatementSource source, List<FinancialStatement> statements) {}

    private static boolean hasFinancialData(FinancialStatement statement) {
        return hasBalanceSheetData(statement.balanceSheet())
            || hasIncomeStatementData(statement.income())
            || hasCashFlowStatementData(statement.cashFlow());
    }

    private static boolean hasBalanceSheetData(FinancialStatement.BalanceSheetSt data) {
        return data != null && Stream.of(
                data.currentAssets(),
                data.totalAssets(),
                data.currentLiabilities(),
                data.totalLiabilities(),
                data.cashAndEquivalents(),
                data.inventory(),
                data.accountsReceivable(),
                data.accountsPayable(),
                data.currentDebt(),
                data.longTermDebt(),
                data.netDebt(),
                data.totalDebt(),
                data.stockHoldersEquity()
            )
            .anyMatch(Objects::nonNull);
    }

    private static boolean hasIncomeStatementData(FinancialStatement.IncomeSt data) {
        return data != null && Stream.of(
            data.totalRevenue(),
            data.costOfRevenue(),
            data.grossProfit(),
            data.operatingExpense(),
            data.ebit(),
            data.ebitda(),
            data.pretaxIncome(),
            data.interestIncome(),
            data.interestExpense(),
            data.taxProvision(),
            data.netIncome(),
            data.dilutedEPS()
        ).anyMatch(Objects::nonNull);
    }

    private static boolean hasCashFlowStatementData(FinancialStatement.CashFlowSt data) {
        return data != null && Stream.of(
            data.stockIssuance(),
            data.dividendsPaid(),
            data.operatingCashFlow(),
            data.capex(),
            data.freeCashFlow()
        ).anyMatch(Objects::nonNull);
    }

    private void persistBalanceSheets(Long corporateId, List<FinancialStatement> statements) {
        Map<FinancialStatement.Period, FinancialStatement> incoming = new LinkedHashMap<>();

        for (var statement : statements) {
            nonNull(statement, "statement");
            nonNull(statement.period(), "statement.period");
            nonNull(statement.period().date(), "statement.period.date");
            nonNull(statement.period().type(), "statement.period.type");

            var period = statement.period();
            if (incoming.putIfAbsent(period, statement) != null)
                throw new IllegalStateException("Duplicate financial statement for period " + period);
        }

        if (incoming.isEmpty())
            throw new IllegalStateException("No usable balance sheets for corporate id: " + corporateId);

        var corporate = corporateRepository.findById(corporateId)
            .orElseThrow(() -> new IllegalStateException("Corporate not found: " + corporateId));

        var reportDates = incoming.keySet().stream()
            .map(FinancialStatement.Period::date)
            .distinct()
            .toList();

        Map<FinancialStatement.Period, FinancialReport> reports = new HashMap<>();
        var financialReports = financialReportRepository.findByCorporateIdAndReportDates(corporateId, reportDates);
        for (var report : financialReports)
            reports.put(
                new FinancialStatement.Period(report.getReportDate(), report.getPeriodType()),
                report
            );

        Map<Long, BalanceSheet> balanceSheets = new HashMap<>();
        Map<Long, IncomeStatement> incomeStatements = new HashMap<>();
        Map<Long, CashFlowStatement> cashFlowStatements = new HashMap<>();

        if (!reports.isEmpty()) {
            var reportIds = reports.values().stream().map(FinancialReport::getId).toList();

            var sheets = balanceSheetRepository.findByFinancialReportIds(reportIds);
            for (var sheet : sheets)
                balanceSheets.put(sheet.getFinancialReport().getId(), sheet);

            var incomes = incomeStatementRepository.findByFinancialReportIds(reportIds);
            for (var income : incomes)
                incomeStatements.put(income.getFinancialReport().getId(), income);

            var cashFlows = cashFlowStatementRepository.findByFinancialReportId(reportIds);
            for (var cashFlow : cashFlows)
                cashFlowStatements.put(cashFlow.getFinancialReport().getId(), cashFlow);
        }

        Map<String, Currency> currencies = new HashMap<>();
        for (var statement : incoming.values()) {
            var period = statement.period();
            var report = reports.get(period);

            if (report == null) {
                var currency = currencies.computeIfAbsent(
                    statement.currency(),
                    code -> currencyRepository.findById(code)
                        .orElseThrow(() -> new IllegalStateException("Unsupported currency " + code))
                );

                report = financialReportRepository.save(
                    new FinancialReport(corporate, currency, period.date(), period.type(), period.date().getYear())
                );
                reports.put(period, report);
            } else if (!report.getCurrency().getCode().equals(statement.currency()))
                throw new IllegalStateException("Currency conflict: corporateId=%s, period=%s, existing=%ss, incoming=%s"
                    .formatted(corporateId, period, report.getCurrency().getCode(), statement.currency()));

            if (hasBalanceSheetData(statement.balanceSheet())) {
                var balanceSheet = balanceSheets.get(report.getId());
                boolean isNewBalanceSheet = balanceSheet == null;
                if (isNewBalanceSheet)
                    balanceSheet = BalanceSheet.builder(report).build();
                BalanceSheetMapper.apply(balanceSheet, statement.balanceSheet());
                if (isNewBalanceSheet)
                    balanceSheets.put(report.getId(), balanceSheetRepository.save(balanceSheet));
            }

            if (hasIncomeStatementData(statement.income())) {
                var income = incomeStatements.get(report.getId());
                boolean isNewIncome = income == null;
                if (isNewIncome) income = IncomeStatement.builder(report).build();
                IncomeStatementMapper.apply(income, statement.income());
                if (isNewIncome) incomeStatements.put(report.getId(), incomeStatementRepository.save(income));
            }

            if (hasCashFlowStatementData(statement.cashFlow())) {
                var cashFlow = cashFlowStatements.get(report.getId());
                boolean isNewCashFlow = cashFlow == null;
                if (isNewCashFlow)
                    cashFlow = CashFlowStatement.builder(report).build();
                CashFlowStatementMapper.apply(cashFlow, statement.cashFlow());
                if (isNewCashFlow) cashFlowStatements.put(report.getId(), cashFlowStatementRepository.save(cashFlow));
            }

        }
    }

    private void scheduleRetryAfterFailure(CorporateFinancialsClaim claim, Duration delay) {
        boolean interrupted = Thread.interrupted();

        try {
            if (!taskRepository.scheduleRetry(claim, delay))
                log.debug(
                    "Corporate financials retry ignored for superseded claim: task={}, version={}",
                    claim.taskId(),
                    claim.claimVersion()
                );
        } catch (RuntimeException e) {
            log.error(
                "Could not schedule corporate financials retry; recovery will rely on lease expiry: task={}, version={}",
                claim.taskId(), claim.claimVersion(),
                e
            );
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

}
