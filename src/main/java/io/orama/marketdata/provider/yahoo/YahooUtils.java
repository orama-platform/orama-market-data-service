package io.orama.marketdata.provider.yahoo;

import lombok.experimental.UtilityClass;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

import static io.orama.marketdata.common.DateUtils.beforeYearsAsEpochSeconds;
import static io.orama.marketdata.common.DateUtils.tomorrowStartOfDay;
import static io.orama.marketdata.provider.yahoo.YahooField.fields;
import static io.orama.marketdata.provider.yahoo.YahooModule.modules;

@UtilityClass
public class YahooUtils {
    static String currencyCode(String reportedUnit) {
        return switch (reportedUnit) {
            case "GBp" -> "GBX";
            case "ZAc" -> "ZAC";
            default -> reportedUnit;
        };
    }

    public static URI quoteSummaryUri(URI origin, String ticker, String crumb) {
        return UriComponentsBuilder
            .fromUri(origin.resolve("/"))
            .path("v10/finance/quoteSummary/{ticker}")
            .queryParam("modules", modules())
            .queryParam("crumb", crumb)
            .build(ticker);
    }

    public static URI timeseriesUri(URI origin, String ticker, String crumb, int timeframeInYears) {
        return UriComponentsBuilder
            .fromUri(origin.resolve("/"))
            .path("ws/fundamentals-timeseries/v1/finance/timeseries/{ticker}")
            .queryParam("period1", beforeYearsAsEpochSeconds(timeframeInYears))
            .queryParam("period2", tomorrowStartOfDay())
            .queryParam("type", fields())
            .queryParam("crumb", crumb)
            .build(ticker);
    }


}
