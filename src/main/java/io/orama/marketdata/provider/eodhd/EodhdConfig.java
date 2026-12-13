package io.orama.marketdata.provider.eodhd;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EodhdProperties.class)
public class EodhdConfig {
}
