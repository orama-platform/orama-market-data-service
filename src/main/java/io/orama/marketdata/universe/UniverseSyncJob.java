package io.orama.marketdata.universe;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component("universeJob")
@RequiredArgsConstructor
@ConditionalOnProperty(
    prefix = "orama.universe",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class UniverseSyncJob {

    private final UniverseSyncDispatcher dispatcher;

    @Scheduled(cron = "${orama.universe.cron}", zone = "UTC", scheduler = "ingestionTaskScheduler")
    public void run() {
        dispatcher.dispatch();
    }

}
