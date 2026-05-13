package io.orama.marketdata.universe;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
    prefix = "orama.universe",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class UniverseJob {

    private final UniverseService universeService;

    @Scheduled(cron = "${orama.universe.cron}", zone = "UTC", scheduler = "ingestionTaskScheduler")
    public void run() {
        universeService.dispatch();
    }

}
