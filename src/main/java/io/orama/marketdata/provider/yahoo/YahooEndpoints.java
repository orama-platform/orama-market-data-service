package io.orama.marketdata.provider.yahoo;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;

@ConfigurationProperties("orama.providers.yahoo")
public record YahooEndpoints(
    @DefaultValue("https://fc.yahoo.com") URI cookieOrigin,
    @DefaultValue("https://query1.finance.yahoo.com") URI financeOrigin,
    @DefaultValue("https://query2.finance.yahoo.com") URI quoteOrigin
) {
    public YahooEndpoints {
        checkOrigin(cookieOrigin);
        checkOrigin(financeOrigin);
        checkOrigin(quoteOrigin);
    }

    private static void checkOrigin(URI origin) {
        if (origin == null || origin.getHost() == null || origin.getUserInfo() != null
            || origin.getQuery() != null || origin.getFragment() != null
            || (!origin.getPath().isEmpty() && !origin.getPath().equals("/"))
            || !("https".equals(origin.getScheme())
                || ("http".equals(origin.getScheme()) && "127.0.0.1".equals(origin.getHost()))))
            throw new IllegalArgumentException("Yahoo endpoints must be HTTPS origins or loopback HTTP origins");
    }
}
