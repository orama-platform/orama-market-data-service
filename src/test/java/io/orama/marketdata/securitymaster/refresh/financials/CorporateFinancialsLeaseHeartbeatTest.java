package io.orama.marketdata.securitymaster.refresh.financials;

import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties.JobProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CorporateFinancialsLeaseHeartbeatTest {

    @Test
    void renewsWithTheFinancialsLeaseDurationBeforePersistence() {
        var snapshotSettings = jobSettings(Duration.ofMinutes(5));
        var financialsSettings = jobSettings(Duration.ofMinutes(10));
        var properties = new SecurityMasterProperties(snapshotSettings, financialsSettings, 1, 5, Duration.ofDays(7));
        var repository = mock(CorporateFinancialsTaskRepository.class);
        var claim = new CorporateFinancialsClaim(1L, 2L, 1L);
        when(repository.renew(eq(claim), any(Duration.class))).thenReturn(true);
        var heartbeat = new CorporateFinancialsLeaseHeartbeat(repository, properties);

        try (var handle = heartbeat.start(claim)) {
            handle.finishFetch();
        } finally {
            heartbeat.close();
        }

        verify(repository).renew(claim, financialsSettings.leaseDuration());
    }

    private static JobProperties jobSettings(Duration leaseDuration) {
        return new JobProperties(
            "YAHOO", "-", 1, Duration.ofDays(30), Duration.ofHours(1), leaseDuration,
            Duration.ofMinutes(1), Duration.ofMinutes(10), 120
        );
    }
}
