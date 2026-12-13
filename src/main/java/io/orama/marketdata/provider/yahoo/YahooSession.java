package io.orama.marketdata.provider.yahoo;

public record YahooSession(
    String cookie,
    String crumb
){}