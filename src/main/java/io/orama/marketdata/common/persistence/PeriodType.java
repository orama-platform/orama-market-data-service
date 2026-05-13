package io.orama.marketdata.common.persistence;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.isBlank;

public enum PeriodType {
    Y("Y", "YEAR", "12M"),
    Q("Q", "QUARTER", "3M");

    private final Set<String> labels;

    private static final Map<String, PeriodType> LABEL_TO_TYPE = Arrays.stream(values())
        .flatMap(type -> type.labels.stream()
            .map(label -> Map.entry(label, type)))
        .collect(Collectors.toUnmodifiableMap(
            Map.Entry::getKey,
            Map.Entry::getValue
        ));

    PeriodType(String... labels) {
        this.labels = Arrays.stream(labels)
            .map(PeriodType::normalize)
            .collect(Collectors.toUnmodifiableSet());
    }

    public static PeriodType of(String label) {
        if (isBlank(label)) return null;

        return LABEL_TO_TYPE.get(normalize(label));
    }

    private static String normalize(String label) {
        return label.strip().toUpperCase(Locale.ROOT);
    }

}
