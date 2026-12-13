# Orama Market Data Service

Market data ingestion and normalization for Orama Platform.

## Run locally

You need Java 25, an empty PostgreSQL database with a user who can create
objects in its schema, and an EODHD API key.

Run these commands from the repository root with your own database connection,
credentials, and API key.

```sh
export DB_URL='jdbc:postgresql://localhost:5432/orama_market_data'
export DB_USERNAME='<database-user>'
export DB_PASSWORD='<database-password>'
export EODHD_API_KEY='<eodhd-api-key>'
./gradlew bootRun
```

Once the app starts, check that it is ready.

```sh
curl --fail http://localhost:8080/actuator/health/readiness
```
