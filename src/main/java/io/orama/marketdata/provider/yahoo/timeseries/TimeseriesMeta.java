package io.orama.marketdata.provider.yahoo.timeseries;

import java.util.List;

public record TimeseriesMeta(
    List<String> symbol,
    List<String> type
){}
