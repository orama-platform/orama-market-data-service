package io.orama.marketdata.common.task;

public enum TaskTable {
    UNIVERSE_DISCOVERY("universe_discovery_task"),
    CORPORATE_SNAPSHOT("corporate_snapshot_task"),
    CORPORATE_FINANCIALS("corporate_financials_task"),
    ;

    private final String sqlName;

    TaskTable(String sqlName) {
        this.sqlName = sqlName;
    }

    String sqlName() {
        return sqlName;
    }
}
