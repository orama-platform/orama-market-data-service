package io.orama.marketdata.financials.cashflow;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CashFlowStatementRepository extends JpaRepository<CashFlowStatement, Long> {

    @Query("""
        select cashFlow
        from CashFlowStatement cashFlow
        join fetch cashFlow.financialReport
        where cashFlow.financialReport.id in :reportIds
        """)
    List<CashFlowStatement> findByFinancialReportId(@Param("reportIds") Collection<Long> reportIds);

}
