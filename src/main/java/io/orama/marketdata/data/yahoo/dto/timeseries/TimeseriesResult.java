package io.orama.marketdata.data.yahoo.dto.timeseries;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
@Getter
public class TimeseriesResult{

    private final Map<String, JsonNode> metrics = new HashMap<>();
    private TimeseriesMeta meta;
    private List<Long> timestamp;

    public Map<String, JsonNode> getMetrics() {
        return Map.copyOf(metrics);
    }

    @JsonAnySetter
    public void addMetric(String key, JsonNode value) {
        if ("meta".equals(key) || "timestamp".equals(key)) return;
        metrics.put(key, value);
    }

}
