package io.orama.marketdata.universe;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(UniverseProperties.class)
public class UniverseConfig {
}
