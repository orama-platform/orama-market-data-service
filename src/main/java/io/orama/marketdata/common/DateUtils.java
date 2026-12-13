package io.orama.marketdata.common;

import lombok.experimental.UtilityClass;

import java.time.LocalDate;
import java.time.ZoneOffset;

@UtilityClass
public class DateUtils {

    public static LocalDate beforeYears(int timeframe) {
        return LocalDate.now(ZoneOffset.UTC).minusYears(timeframe)
            .withDayOfYear(1)
            .atStartOfDay()
            .toLocalDate();
    }

    public static long beforeYearsAsEpochSeconds(int timeframe) {
        return LocalDate.now(ZoneOffset.UTC).minusYears(timeframe)
            .withDayOfYear(1)
            .atStartOfDay()
            .toEpochSecond(ZoneOffset.UTC);
    }

    public static long tomorrowStartOfDay() {
        return LocalDate.now(ZoneOffset.UTC)
            .plusDays(1)
            .atStartOfDay()
            .toEpochSecond(ZoneOffset.UTC);
    }

}
