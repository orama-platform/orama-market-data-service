package io.orama.marketdata.provider.yahoo;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
@EnableConfigurationProperties(YahooEndpoints.class)
public class YahooConfig {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    @Bean
    public RestClient yahooRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .build();

        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(TIMEOUT);

        return RestClient.builder()
            .requestFactory(requestFactory)
            .defaultHeader(HttpHeaders.USER_AGENT, "Mozilla/5.0")
            .defaultHeader(HttpHeaders.ACCEPT, "application/json,text/plain,*/*")
            .defaultHeader(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en,q=0.9")
            .build();
    }

}
