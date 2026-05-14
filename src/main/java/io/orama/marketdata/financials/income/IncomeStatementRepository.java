package io.orama.marketdata.financials.income;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface IncomeStatementRepository extends JpaRepository<IncomeStatement, Long> {


    @Query("""
        select income
        from IncomeStatement income
        join fetch income.financialReport
        where income.financialReport.id in :reportIds
        """)
    List<IncomeStatement> findByFinancialReportIds(@Param("reportIds") Collection<Long> reportIds);
}
