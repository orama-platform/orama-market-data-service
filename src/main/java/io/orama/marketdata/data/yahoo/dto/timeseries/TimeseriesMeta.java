package io.orama.marketdata.data.yahoo.dto.timeseries;

import java.util.List;

public record TimeseriesMeta(
    List<String> symbol,
    List<String> type
){}
