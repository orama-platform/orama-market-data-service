# Changelog

This changelog follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.1.0] - 2026-12-13

### Added

- Scheduled reconciliation of exchange listings and delistings from EODHD.
- Security master refresh using EODHD corporate identifiers and Yahoo Finance company profiles, instrument snapshots, and quotes.
- Dividend history ingestion from Yahoo Finance.
- Configurable ingestion of annual balance sheets, income statements, and cash flow statements from Yahoo Finance.
- Liveness and readiness endpoints, including a database connectivity check for readiness.
