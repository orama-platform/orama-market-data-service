package io.orama.marketdata.financials;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface FinancialReportRepository extends JpaRepository<FinancialReport, Long> {

    @Query("""
        select report
        from FinancialReport report
        join fetch report.currency
        where report.corporate.id = :corporateId
            and report.reportDate in :reportDates
        """)
    List<FinancialReport> findByCorporateIdAndReportDates(
        @Param("corporateId") Long corporateId,
        @Param("reportDates")Collection<LocalDate> reportDates
        );

}
