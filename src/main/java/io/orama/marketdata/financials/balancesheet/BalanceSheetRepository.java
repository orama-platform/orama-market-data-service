package io.orama.marketdata.financials.balancesheet;

import io.orama.marketdata.securitymaster.corporate.Corporate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface BalanceSheetRepository extends JpaRepository<BalanceSheet, Long> {

    @Query("""
        Select bs
        From BalanceSheet bs
        where bs.financialReport.corporate = :corporate
            and bs.financialReport.reportDate >= :date
        """)
    List<BalanceSheet> findStatementByCorporate(
        @Param("corporate") Corporate corporate,
        @Param("date") LocalDate date
        );

    @Query("""
        select bs
        from BalanceSheet bs
        join fetch bs.financialReport
        where bs.financialReport.id in :reportIds
        """)
    List<BalanceSheet> findByFinancialReportIds(@Param("reportIds") Collection<Long> reportIds);

}
