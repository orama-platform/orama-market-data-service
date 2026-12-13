package io.orama.marketdata.securitymaster.refresh;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SecurityMasterProperties.class)
public class SecurityMasterConfig {
}
