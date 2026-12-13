package io.orama.marketdata.provider.yahoo;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

@Component("sessionManager")
public class YahooSessionManager {

    private final AtomicReference<YahooSession> currentSession = new AtomicReference<>();

    private final RestClient restClient;
    private final YahooEndpoints endpoints;

    public YahooSessionManager(@Qualifier("yahooRestClient") RestClient restClient, YahooEndpoints endpoints) {
        this.restClient = Objects.requireNonNull(restClient);
        this.endpoints = Objects.requireNonNull(endpoints);
    }

    public <T> T withRetry(Function<YahooSession, T> request) {
        for (int attempt = 0; ; attempt++) {
            YahooSession session = getCurrentSession();

            try {
                return request.apply(session);
            } catch (RestClientResponseException e) {
                if (!HttpStatus.UNAUTHORIZED.equals(e.getStatusCode()))
                    throw e;

                invalidate(session);
                // gives one retry with a replacement session after 401
                if (attempt >= 1) throw e;
            }
        }
    }

    private YahooSession getCurrentSession() {
        YahooSession session = currentSession.get();
        if (session == null) {
            synchronized (this) {
                session = currentSession.get();
                if (session == null) {
                    session = createSession();
                    currentSession.set(session);
                }
            }
        }

        return session;
    }

    private YahooSession createSession() {
        String cookie = cookie();
        return new YahooSession(cookie, crumb(cookie));
    }

    private String cookie() {
        var response = restClient.get()
            .uri(endpoints.cookieOrigin())
            .exchange((_, resp) -> {
                if (HttpStatus.TOO_MANY_REQUESTS.equals(resp.getStatusCode()))
                    throw HttpClientErrorException.create(
                        HttpStatus.TOO_MANY_REQUESTS, resp.getStatusText(), resp.getHeaders(), null, null
                    );

                List<String> cookies = resp.getHeaders().get(HttpHeaders.SET_COOKIE);
                if (CollectionUtils.isEmpty(cookies))
                    throw new YahooException("Yahoo Cookie response did not contain Set-Cookie header");
                return cookies;
            });

        return response.stream()
            .map(this::cookiePair)
            .filter(cookie -> !cookie.isBlank())
            .reduce((left, right) -> left + ";" + right)
            .orElseThrow(() -> new YahooException("Could not build Yahoo Cookie Header"));
    }

    private String cookiePair(String cookie) {
        int index = cookie.indexOf(";");
        return index >= 0
            ? cookie.substring(0, index)
            : cookie;
    }

    private String crumb(String cookie) {
        String crumb =  restClient.get()
            .uri(endpoints.financeOrigin().resolve("/v1/test/getcrumb"))
            .header(HttpHeaders.COOKIE, cookie)
            .retrieve()
            .body(String.class);

        if (StringUtils.isBlank(crumb))
            throw new YahooException("Yahoo returned an empty crumb");

        return crumb;
    }

    private void invalidate(YahooSession session) {
        Objects.requireNonNull(session);
        currentSession.compareAndSet(session, null);
    }

}
