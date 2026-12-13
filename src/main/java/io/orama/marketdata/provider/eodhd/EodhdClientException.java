package io.orama.marketdata.provider.eodhd;

import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClientResponseException;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.StringJoiner;

public class EodhdClientException extends RuntimeException {

    public EodhdClientException(String message) {
        super(message);
    }

    private EodhdClientException(String message, RestClientResponseException cause) {
        super(message, cause);
    }

    static EodhdClientException forRequest(String context, RuntimeException failure) {
        // Client exception messages, bodies, headers and nested failures can all contain credentials.
        var visited = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        var types = new StringJoiner(" -> ");
        for (Throwable cause = failure; cause != null && visited.add(cause); cause = cause.getCause()) {
            if (cause instanceof RestClientResponseException http) {
                var status = http.getStatusCode();
                var reason = "HTTP " + status.value();
                var safeCause = new RestClientResponseException(
                    reason, status, "", retryHeaders(http.getResponseHeaders()), null, null
                );
                return new EodhdClientException(context + " (" + reason + ")", safeCause);
            }
            types.add(cause.getClass().getName());
        }
        return new EodhdClientException(context + " (" + types + ")");
    }

    private static HttpHeaders retryHeaders(HttpHeaders headers) {
        var value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null || value.isBlank())
            return HttpHeaders.EMPTY;

        var format = DateTimeFormatter.RFC_1123_DATE_TIME;
        String retryAfter;
        try {
            retryAfter = Long.toString(Long.parseLong(value.strip()));
        } catch (NumberFormatException invalidSeconds) {
            try {
                retryAfter = ZonedDateTime.parse(value.strip(), format).format(format);
            } catch (DateTimeParseException invalidDate) {
                // ProviderRequestGuard uses its configured minimum when Retry-After is unusable.
                return HttpHeaders.EMPTY;
            }
        }

        var safeHeaders = new HttpHeaders();
        safeHeaders.set(HttpHeaders.RETRY_AFTER, retryAfter);
        return safeHeaders;
    }
}
