package io.orama.marketdata.common.task;

import io.orama.marketdata.securitymaster.refresh.SecurityMasterProperties;
import io.orama.marketdata.universe.UniverseProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.scheduling.support.CronExpression;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class IngestionCadenceTest {

    @Test
    void enablesTheV1JobsWithUtcCadenceAndLeavesStatementsOptIn() throws IOException {
        var environment = new MockEnvironment();
        for (var source : new YamlPropertySourceLoader().load("ingestion", new ClassPathResource("application.yml")))
            environment.getPropertySources().addLast(source);

        var binder = Binder.get(environment);
        var universe = binder.bindOrCreate("orama.universe", UniverseProperties.class);
        var securityMaster = binder.bindOrCreate("orama.security-master", SecurityMasterProperties.class);
        var start = Instant.parse("2026-01-01T00:00:00Z").atZone(ZoneOffset.UTC);

        assertThat(universe.enabled()).isTrue();
        assertThat(universe.provider()).isEqualTo("EODHD");
        assertThat(universe.batchSize()).isOne();
        assertThat(CronExpression.parse(universe.cron()).next(start)).isEqualTo(start.plusMinutes(15));
        assertThat(securityMaster.snapshot().batchSize()).isEqualTo(20);
        assertThat(securityMaster.parallel()).isEqualTo(3);
        assertThat(securityMaster.snapshot().refreshInterval()).isEqualTo(Duration.ofDays(7));
        assertThat(CronExpression.parse(securityMaster.snapshot().cron()).next(start)).isEqualTo(start.plusMinutes(5));
        assertThat(securityMaster.statement().cron()).isEqualTo("-");
    }
}
