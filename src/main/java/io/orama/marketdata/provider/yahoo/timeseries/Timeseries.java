package io.orama.marketdata.provider.yahoo.timeseries;

import java.util.List;

public record Timeseries(
    List<TimeseriesResult> result,
    Object error
){}
