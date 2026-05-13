package io.orama.marketdata.common.validation;

import lombok.experimental.UtilityClass;

@UtilityClass
public class Errors {

    public static final String NON_NULL_ERROR = "%s must not be null";
    public static final String NOT_BLANK_ERROR = "%s must not be blank";
    public static final String NON_NEGATIVE_ERROR = "%s must not be negative";
    public static final String POSITIVE_ERROR = "%s must be positive";
    public static final String INVALID_LENGTH_ERROR = "%s must not be longer than %d characters";
    public static final String INVALID_REGEX_ERROR = "%s does not match required format %s";
    public static final String INVALID_RANGE_ERROR = "invalid range for %s";
    public static final String INVALID_MIC_ERROR = "Exchange mic must be exactly 4 uppercase letters or digits";
    public static final String DATE_ON_OR_AFTER_ERROR = "%s must be on or after %s";

    public static final String NO_CORPORATE_IDENTITY = "No corporate identity with a LEI or CIK for %s";
}
