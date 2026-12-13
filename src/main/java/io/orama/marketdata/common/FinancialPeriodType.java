package io.orama.marketdata.common;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.isBlank;

public enum FinancialPeriodType {
    Y("Y", "YEAR", "12M"),
    Q("Q", "QUARTER", "3M");

    private final Set<String> labels;

    private static final Map<String, FinancialPeriodType> LABEL_TO_TYPE = Arrays.stream(values())
        .flatMap(type -> type.labels.stream()
            .map(label -> Map.entry(label, type)))
        .collect(Collectors.toUnmodifiableMap(
            Map.Entry::getKey,
            Map.Entry::getValue
        ));

    FinancialPeriodType(String... labels) {
        this.labels = Arrays.stream(labels)
            .map(FinancialPeriodType::normalize)
            .collect(Collectors.toUnmodifiableSet());
    }

    public static FinancialPeriodType of(String label) {
        if (isBlank(label)) return null;

        return LABEL_TO_TYPE.get(normalize(label));
    }

    private static String normalize(String label) {
        return label.strip().toUpperCase(Locale.ROOT);
    }

}
