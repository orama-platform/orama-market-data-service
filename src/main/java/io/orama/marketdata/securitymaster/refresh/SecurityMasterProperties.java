package io.orama.marketdata.securitymaster.refresh;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.notBlank;
import static io.orama.marketdata.common.validation.DomainChecks.positive;

@ConfigurationProperties(prefix = "orama.security-master")
public record SecurityMasterProperties(
    @NotNull @Valid JobProperties snapshot,
    @NotNull @Valid JobProperties statement,
    @DefaultValue("3") Integer parallel,
    @DefaultValue("5") Integer timeframeInYears,
    @DefaultValue("P7D") Duration snapshotMaxQuoteAge
) {

    public SecurityMasterProperties {
        nonNull(snapshot, "snapshot");
        nonNull(statement, "statement");
        positive(parallel, "parallel");
        positive(timeframeInYears, "timeframeInYears");
        positive(snapshotMaxQuoteAge, "snapshotMaxQuoteAge");
    }

    public record JobProperties(
        String provider,
        @DefaultValue("-") String cron,
        @DefaultValue("1") Integer batchSize,
        @DefaultValue("P30D") Duration refreshInterval,
        @DefaultValue("PT15M") Duration retryDelay,
        @DefaultValue("PT5M") Duration leaseDuration,
        @DefaultValue("PT30S") Duration heartbeatInterval,
        @DefaultValue("PT10M") Duration maxFetchDuration,
        @DefaultValue("120") Integer persistenceTimeoutSeconds
    ){
        public JobProperties {
            notBlank(provider, "provider");
            notBlank(cron, "cron");
            positive(batchSize, "batchSize");
            positive(refreshInterval, "refreshInterval");
            positive(retryDelay, "retryDelay");
            positive(leaseDuration, "leaseDuration");
            positive(heartbeatInterval, "heartbeatInterval");
            positive(maxFetchDuration, "maxFetchDuration");
            positive(persistenceTimeoutSeconds, "persistenceTimeoutSeconds");

            if (heartbeatInterval.compareTo(leaseDuration.dividedBy(3)) > 0)
                throw new IllegalArgumentException("heartbeatInterval must not exceed one third of leaseDuration");

            if (leaseDuration.compareTo(Duration.ofSeconds(persistenceTimeoutSeconds)) <= 0)
                throw new IllegalArgumentException("leaseDuration must exceed persistenceTimeoutSeconds");
        }
    }
}
