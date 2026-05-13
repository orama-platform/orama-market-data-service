package io.orama.marketdata.data.eodhd;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "orama.providers.eodhd")
public record EodhdProperties(
    String baseUrl,
    String token
){}
