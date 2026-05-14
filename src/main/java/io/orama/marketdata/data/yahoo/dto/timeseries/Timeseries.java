package io.orama.marketdata.data.yahoo.dto.timeseries;

import java.util.List;

public record Timeseries(
    List<TimeseriesResult> result,
    Object error
){}
