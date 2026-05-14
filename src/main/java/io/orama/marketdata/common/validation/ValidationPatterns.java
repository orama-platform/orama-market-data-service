package io.orama.marketdata.common.validation;

import java.util.regex.Pattern;

public final class ValidationPatterns {

    public static final String MIC_REGEX = "^[A-Z0-9]{4}$";
    public static final String COUNTRY_ISO2_REGEX = "^[A-Z]{2}$";
    public static final String COUNTRY_ISO3_REGEX = "^[A-Z]{3}$";
    public static final String CURRENCY_CODE_REGEX = "^[A-Z]{3}$";
    public static final String PROVIDER_CODE_REGEX = "^[A-Z0-9]{1,32}$";
    public static final String LEI_REGEX = "^[A-Z0-9]{18}[0-9]{2}$";
    public static final String CIK_REGEX = "^[A-Z0-9]{10}$";
    public static final String ISIN_REGEX = "^[A-Z]{2}[A-Z0-9]{9}[0-9]$";

    public static final Pattern MIC = Pattern.compile(MIC_REGEX);
    public static final Pattern PROVIDER_CODE = Pattern.compile(PROVIDER_CODE_REGEX);
    public static final Pattern LEI = Pattern.compile(LEI_REGEX);
    public static final Pattern CIK = Pattern.compile(CIK_REGEX);
    public static final Pattern ISIN = Pattern.compile(ISIN_REGEX);

    private ValidationPatterns() {}
}
