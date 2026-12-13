package io.orama.marketdata.provider.yahoo;

import java.util.Arrays;
import java.util.stream.Collectors;

public enum YahooModule {

    SUMMARY_DETAIL("summaryDetail"),
    SUMMARY_PROFILE("summaryProfile"),
    PRICE("price"),
    DEFAULT_KEY_STATISTICS("defaultKeyStatistics");

    private final String module;

    YahooModule(String module) {
        this.module = module;
    }

    public String value() {
        return module;
    }

    public static String modules() {
        return Arrays.stream(values())
            .map(YahooModule::value)
            .collect(Collectors.joining(","));
    }

}
