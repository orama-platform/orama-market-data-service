package io.orama.marketdata;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("disabled")
public class DatabaseResetConfig {

    @Bean
    FlywayMigrationStrategy resetDatabase() {
        return flyway -> {
            flyway.clean();
            flyway.migrate();
        };
    }

}
