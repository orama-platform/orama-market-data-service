# Orama Market Data Service

## Overview

Orama Market Data Service ingests and normalizes market and company data for Orama Platform. It stores listings, quotes, dividends, and financial statements in PostgreSQL.

## Features

Ingestion uses provider interfaces. The service ships with these default implementations.

| Capability | Default data provider | Interface |
| --- | --- | --- |
| Exchange listing and delisting reconciliation | EODHD | `UniverseProvider` |
| Corporate identity lookup | EODHD | `CorporateIdentityProvider` |
| Company profiles, instrument snapshots, and quotes | Yahoo Finance | `CorporateSnapshotProvider` |
| Dividend history | Yahoo Finance | `DividendProvider` |
| Annual balance sheets, income statements, and cash flow statements | Yahoo Finance | `FinancialStatementProvider` |

To use another data provider, implement the interfaces for the capabilities you need, wire them as Spring beans, and configure the corresponding provider settings and exchange mappings. Corporate identity lookup and dividend refresh also require updating the EODHD-specific request handling and Yahoo-specific job condition, respectively.

## Technology stack

Java, Spring Boot (Spring Data JPA and Actuator), PostgreSQL, Flyway, and Gradle. Tests use JUnit and Testcontainers.

## Prerequisites

- A JDK matching the Java toolchain in [build.gradle](build.gradle).
- A PostgreSQL database with a user that can apply Flyway migrations and read and write application data. Use an empty database for a fresh instance.
- An EODHD API key and outbound HTTPS access to EODHD and Yahoo Finance for the default providers.
- A running Docker daemon for integration tests, which start PostgreSQL 19.0.

## Configuration

Export these variables before starting the service.

| Variable | Value |
| --- | --- |
| `DB_URL` | PostgreSQL JDBC URL, e.g. `jdbc:postgresql://localhost:5432/orama_market_data` |
| `DB_USERNAME`, `DB_PASSWORD` | Database credentials |
| `EODHD_API_KEY` | EODHD API key |

Configure listing sync with `UNIVERSE_CRON` and snapshot refresh with `SECURITY_MASTER_SNAPSHOT_CRON`. Set `UNIVERSE_ENABLED=false` to disable listing sync. Financial statement refresh is disabled by default. Set `SECURITY_MASTER_STATEMENT_CRON` to enable it. All schedules use Spring cron expressions in UTC.

## Getting started

Run from the repository root using the Gradle wrapper.

```sh
./gradlew build -PreleaseVersion=0.1.0  # Build and run tests
./gradlew test                        # Run tests only
./gradlew bootRun                     # Start the service
```

Flyway applies migrations at startup. Check readiness, including database connectivity, on the default HTTP port.

```sh
curl --fail http://localhost:8080/actuator/health/readiness
```

## License

[GNU Affero General Public License, version 3](LICENSE).
