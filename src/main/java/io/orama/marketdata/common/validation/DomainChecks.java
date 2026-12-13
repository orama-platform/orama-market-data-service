package io.orama.marketdata.common.validation;

import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import static io.orama.marketdata.common.validation.ValidationPatterns.MIC;
import static io.orama.marketdata.common.validation.Errors.DATE_ON_OR_AFTER_ERROR;
import static io.orama.marketdata.common.validation.Errors.INVALID_LENGTH_ERROR;
import static io.orama.marketdata.common.validation.Errors.INVALID_MIC_ERROR;
import static io.orama.marketdata.common.validation.Errors.INVALID_REGEX_ERROR;
import static io.orama.marketdata.common.validation.Errors.NON_NEGATIVE_ERROR;
import static io.orama.marketdata.common.validation.Errors.NON_NULL_ERROR;
import static io.orama.marketdata.common.validation.Errors.NOT_BLANK_ERROR;
import static io.orama.marketdata.common.validation.Errors.POSITIVE_ERROR;
import static java.math.BigDecimal.ZERO;

@UtilityClass
public class DomainChecks {

    public static <T> T nonNull(T value, String label) {
        return Objects.requireNonNull(value, NON_NULL_ERROR.formatted(label));
    }

    public static String notBlank(String value, String label) {
        String normalized = nonNull(value, label).strip();

        if (normalized.isEmpty())
            throw new IllegalArgumentException(String.format(NOT_BLANK_ERROR, label));

        return normalized;
    }

    public static String validText(String value, String label, int maxLength) {
        String normalized = nonNull(value, label).strip();
        return validNormalizedText(normalized, label, maxLength);
    }

    private static String validNormalizedText(String value, String label, int maxLength) {
        if (value.isBlank())
            throw new IllegalArgumentException(NOT_BLANK_ERROR.formatted(label));
        if (value.length() > maxLength)
            throw new IllegalArgumentException(INVALID_LENGTH_ERROR.formatted(label, maxLength));
        return value;
    }

    public static String validUppercaseText(String value, String label, int maxLength) {
        String normalized = nonNull(value, label).strip().toUpperCase(Locale.ROOT);
        return validNormalizedText(normalized, label, maxLength);
    }

    public static String validRegex(String value, Pattern regex, String label) {
        String checked = nonNull(value, label);
        if (checked.isBlank())
            throw new IllegalArgumentException(NOT_BLANK_ERROR.formatted(label));
        if (!regex.matcher(checked).matches())
            throw new IllegalArgumentException(INVALID_REGEX_ERROR.formatted(label, regex));
        return checked;
    }

    public static String validMic(String mic) {
        String normalized = validUppercaseText(mic, "mic", 4);

        if (!MIC.matcher(normalized).matches())
            throw new IllegalArgumentException(INVALID_MIC_ERROR);

        return normalized;
    }

    public static BigDecimal nonNegative(BigDecimal value, String label) {
        nonNull(value, label);

        if (value.compareTo(ZERO) < 0)
            throw new IllegalArgumentException(String.format(NON_NEGATIVE_ERROR, label));

        return value;
    }

    public static Long positive(Long value, String label) {
        nonNull(value, label);

        if (value <= 0)
            throw new IllegalArgumentException(String.format(POSITIVE_ERROR, label));

        return value;
    }

    public static Duration positive(Duration value, String label) {
        nonNull(value, label);

        if (value.toMillis() <= 0)
            throw new IllegalArgumentException(String.format(POSITIVE_ERROR, label));
        value.toNanos();
        return value;
    }

    public static BigDecimal positive(BigDecimal value, String label) {
        nonNull(value, label);

        if (value.compareTo(ZERO) <= 0)
            throw new IllegalArgumentException(String.format(POSITIVE_ERROR, label));

        return value;
    }

    public static Integer positive(Integer value, String label) {
        nonNull(value, label);

        if (value <= 0)
            throw new IllegalArgumentException(String.format(POSITIVE_ERROR, label));

        return value;
    }

    public static LocalDate onOrAfter(LocalDate value, LocalDate reference, String label) {
        nonNull(value, label);
        nonNull(reference, "reference");

        if (value.isBefore(reference))
            throw new IllegalArgumentException(DATE_ON_OR_AFTER_ERROR.formatted(label, reference));

        return value;
    }

}
