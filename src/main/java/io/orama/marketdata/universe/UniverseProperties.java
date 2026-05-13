package io.orama.marketdata.universe;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

import static io.orama.marketdata.common.validation.DomainChecks.notBlank;
import static io.orama.marketdata.common.validation.DomainChecks.positive;

@ConfigurationProperties(prefix = "orama.universe")
public record UniverseProperties(
    @NotBlank String provider,
    @DefaultValue("-") String cron,
    @DefaultValue("1") Integer batchSize,
    @DefaultValue("true") boolean enabled,
    @DefaultValue("P30D") Duration refreshInterval,
    @DefaultValue("PT24H") Duration retryDelay,
    @DefaultValue("PT5M") Duration leaseDuration,
    @DefaultValue("PT30S") Duration heartbeatInterval,
    @DefaultValue("PT10M") Duration maxFetchDuration,
    @DefaultValue("120") int reconciliationTimeoutSeconds
) {

    public UniverseProperties {
        notBlank(provider, "provider");
        positive(batchSize, "batchSize");
        positive(refreshInterval, "refreshInterval");
        positive(retryDelay, "retryDelay");
        positive(leaseDuration, "leaseDuration");
        positive(heartbeatInterval, "heartbeatInterval");
        positive(maxFetchDuration, "maxFetchDuration");
        positive(reconciliationTimeoutSeconds, "reconciliationTimeoutSeconds");

        if (heartbeatInterval.multipliedBy(3).compareTo(leaseDuration) > 0)
            throw new IllegalArgumentException("heartbeatInterval must be at most one third of leaseDuration");

        if (leaseDuration.compareTo(Duration.ofSeconds(reconciliationTimeoutSeconds)) <= 0)
            throw new IllegalArgumentException("leaseDuration must exceed reconciliationTimeoutSeconds");
    }

}
