package io.orama.marketdata.common.task;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class IngestionSchedulingConfig {

    @Bean
    ThreadPoolTaskScheduler ingestionTaskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(3);
        scheduler.setThreadNamePrefix("ingestion-scheduler-");
        scheduler.setAwaitTerminationSeconds(30);
        return scheduler;
    }

    @Bean
    Clock ingestionClock() {
        return Clock.systemUTC();
    }
}
