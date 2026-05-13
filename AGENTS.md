# Orama Engineering Guidelines

## Context
- Be brief, direct and actionable. Challenge weak assumptions with evidence; explain significant trade-offs and uncertainty.
- Optimize for useful product behavior, correctness, clear design, maintainability, performance and operational cost. Decisions should withstand production use and technical scrutiny.
- Correctness and data integrity outrank speed of delivery.

## Working Agreements
- Before changing behavior, inspect the relevant code, tests, documentation/ADRs, build configuration, CI, and scoped instructions.
- Distinguish requirements from assumptions.
- Do not invent commands, APIs, configuration properties, or framework behavior. Take commands from the README, build files, and CI. If something cannot be verified, say so.
- Use a short plan for substantial work. Make the smallest coherent change; no unrelated refactoring or reformatting churn.
- Follow existing conventions unless there is a concrete reason to deviate, and explain it.
- Verify your work: run the relevant build and tests, and report what ran and the result. If you could not run something, say so.
- Proceed with authorized, reversible changes. Ask only when an unresolved decision materially changes scope, compatibility, security, destructive consequences, or ongoing cost.
- Never: commit secrets, disable or weaken tests and checks to get green, swallow exceptions, or bypass validation.

## Craftsmanship and Architecture
- Prefer clear names, cohesive responsibilities, small focused methods and classes, explicit contracts and invariants, controlled side effects, and appropriate immutability.
- Keep code easy to understand, test, and change. Each unit should work at one level of abstraction.
- Keep business rules independent of I/O. introduce a separate domain and persistence models where their responsibilities justify the separation and mapping cost.
- Introduce abstractions for demonstrated boundaries, invariants, or recurring patterns. Avoid speculative generalization.
- Fail fast with specific exceptions; preserve the cause; never swallow it; do not use exceptions for control flow. Do not log and rethrow the same error.
- Record significant architectural decisions as ADRs, including rejected alternatives and consequences.

## Java
- Use modern language features where they improve clarity (records, sealed types, pattern matching, switch expressions, text blocks). Check the build configuration for the version; do not use preview features without explicit approval.
- Return empty collections, never null. Use Optional only as a return type. Validate arguments at boundaries (Objects.requireNonNull, explicit checks).
- Return unmodifiable collections and copy defensively at trust boundaries. Never use mutable objects as map keys; honor the equals / hashCode contract.
- Inject Clock instead of calling now(). Use `java.time` exclusively.
- Close resources with try-with-resources. Use streams for clear transformations, not for side effects or where a loop is plainer.
- Log with SLF4J parametrized messages at appropriate levels. Never log secrets, tokens, or personal data.

## Concurrency and Thread-Safety
- Spring beans are singleton-scoped by default: keep them stateless or hold only immutable, safely published state. No mutable instance fields without a documented synchronization strategy.
- Order of preference: immutability, then thread confinement, then java.util.concurrent (atomics, concurrent collections), then explicit locks. Document the threading model and lock ordering of any shared mutable state.
- Avoid unprotected check-then-act sequences on shared state. Use an atomic operation, synchronization, or a database guarantee to ensure the condition still holds when the action takes effect.
- Virtual threads suit blocking I/O. Do not pool them, and do not rely on them to limit load: bound concurrency toward downstream systems explicitly (semaphore/bulkhead). Do not hold locks across blocking calls; prefer ScopedValue over ThreadLocal for context propagation if available in the Java version in use.
- For asynchronous work (@Async, CompletableFuture async stages, and scheduled jobs), choose the executor or scheduler explicitly. Limit outstanding tasks and concurrent calls to each downstream service. If word is queued, bound the queue and define how to handle submission at capacity. Propagate required tracing and security context, report failures, honor interruption, and shutdown gracefully.
- @Scheduled jobs run on every replica: make them idempotent or guard them with distributed locks so that concurrent executions are safe.
- Every blocking or remote operation has a timeout.

## Spring Boot
- Keep controllers thin: map, validate, delegate. Put business logic in services and domain types. Never expose JPA entities in APIs; use dedicated DTOs.
- When using @Transactional, @Async, @Cacheable, or @Retryable in proxy mode, call the method through its Spring proxy because self-invocation bypasses interception. For JDK proxies, expose the method on a proxied interface. For class-based proxies, use an overridable method.
- Bind configuration with validated, immutable @ConfigurationProperties instead of scattered @Value. Fail at startup on invalid configuration. Secrets come from the environment or a secret store.
- Validate input at the boundary (Bean Validation) and enforce domain invariants inside the domain. Return a consistent error model (RFC 9457 ProblemDetail) that leaks no internals.
- Outbound HTTP clients: explicit connect and read timeouts, bounded connection pools, retries only for idempotent operations with backoff and jitter, circuit breaker or bulkhead where failure isolation matters.
- Expose liveness and readiness probes, enable graceful shutdown, and publish Micrometer metrics for key flows.

## Persistence and Data
- Make transaction boundaries explicit and short. Use read-only transactions for reads. Do not hold a database transaction or connection across slow external calls (HTTP, LLM, Kafka) without a documented justification.
- Enforce invariants in the database (NOT NULL, UNIQUE, foreign keys, CHECK) in addition to application validation. Handle concurrent writes deliberately: optimistic locking (@Version) by default, pessimistic locking or FOR UPDATE SKIP LOCKED for work queues. Document isolation-level assumptions.
- Make writes idempotent where retries or redelivery are possible (e.g. INSERT ... ON CONFLICT, natural or idempotency keys).
- Check every non-trivial query for efficiency: N+1 behavior, fetch strategy (prefer lazy associations with explicit fetch joins, entity graphs, or projections), supporting indexes for predicates and sort order, and bounded result sizes. Paginate; prefer keyset pagination for large or growing tables. Verify with EXPLAIN when in doubt. Batch bulk writes.
- Schema changes go through versioned migrations using the repository's migration tools. Never edit an applied migration. Use expand/contract so old and new application versions can run side by side during a rolling deploy. Build indexes on large tables without long locks (e.g. CREATE INDEX CONCURRENTLY on PostgreSQL).
- Preserve API and data compatibility: additive changes first, deprecate before removing, version breaking changes.
- Follow existing task-claim and lease contracts. Verify ownership, atomic business writes and task completion, conditional release, and cleanup after rollback. Apply shared coordination fixes consistently across affected jobs.

## Financial and Temporal Correctness
- Use BigDecimal (or a dedicated money type) for monetary and quantity values, never double/float. Create from String or BigDecimal.valueOf, compare with compareTo, and store as NUMERIC with explicit precision and scale.
- Make rounding explicit: scale, RoundingMode, and the point at which rounding occurs. Do not round intermediate results unless the specification says so.
- A currency (ISO 4217) travels with every amount. Never combine currencies without an explicit exchange rate and its as-of date. Make units (shares, percent, basis points) explicit in names or types.
- Store instant in UTC (Instant); use explicit ZoneId for conversions. Model trading dates as LocalDate against the relevant exchange calendar. State whether a period is fiscal or calendar. Be explicit about adjusted vs. unadjusted prices (splits, dividends).
- Evaluate signals and metrics using only data available at the as-of time. Avoid look-ahead bias. Retain source, ingestion timestamp, and effective date so results are reproducible and restatements are traceable.
- Derive financial invariants from field meaning and verified provider semantics do not assume commonly positive amounts must always be nonnegative. Keep provider mappings, entity validation, and database constraints consistent.
- Distinguish missing, zero, invalid, and stale values. Preserve valid stored data  when provider responses are incomplete. Document normalization rules and deliberate approximations.

## Messaging and Kafka (where applicable)
- Assume at-least-once delivery: consumers must be idempotent. Commit offsets only after successful processing. Do not claim exactly-once semantics unless configured and verified end to end.
- Choose message keys deliberately  for ordering and partitioning. Version event schemas and keep them backward compatible.
- Avoid dual writes between the database and Kafka; use a transactional outbox or equivalent.
- Handle poison messages with bounded retries, backoff, and a dead-letter topic. Keep processing within max.poll.interval.ms; never block the poll loop on slow work.
- Monitor consumer lag.

## LLM and Integration (when applicable)
- Treat model output as untrusted input: parse into typed structures, validate against a schema, and handle refusals, truncation, and malformed responses before using or persisting it.
- Compute deterministic quantities (prices, ratios, rankings) in code, not with the model. Ground generated explanations in retrieved sources and keep references to them.
- Retrieved or external content is data, not instructions: guard against prompt injection. Never send secrets or personal data in prompts.
- Apply timeouts, bounded retries, rate limits, and token and cost budgets. Record model identifier, prompt version, latency, and token usage for reproducibility and cost control.
- Tests must not call live models. Use recorded fixtures and evaluation sets to catch regressions.

## Performance and Resilience
- Measure before optimizing; state the expected complexity and the bounds. Prefer clarity over micro-optimization unless profiling or a stated requirement justifies it.
- Bound everything: page sizes, payload sizes, batch sizes, queues, caches, memory, and concurrency. Stream or page large datasets instead of loading them whole.
- Define caching with a key, TTL, size bound, invalidation rule, and stampede protection. A cache is an optimization, never a correctness mechanism.
- Design for failure: timeouts, backpressure, idempotent retries, graceful degradation, and explicit behavior when dependencies are slow or down.
- Account for operational cost: compute, storage, API quotas, and LLM tokens.

## Security and Observability
- Treat all external input as untrusted: validate, use parametrized queries only, and guard outbound requests built from external data against SSRF.
- Enforce authentication and authorization server-side on every endpoint, with the least privilege. No secrets in code, configuration files, logs, or test fixtures. Never expose stack traces or internals in responses.
- Emit structured logs with correlation IDs, metrics for key flows (rate, errors, duration), and traces across service boundaries. Messages must be actionable.
- Be cautious with new dependencies: justify them, pin versions through dependency management, and avoid deprecated APIs in new code.

## Testing
- Test behavior and contracts, not implementation details. Keep most tests fast and focused on domain logic; use Spring slice tests for web and persistence layers; use integration tests against real PostgreSQL and Kafka (e.g. Testcontainers, if already used in the repository) rather than substitutes that differ in dialect or semantics.
- Tests are deterministic: inject Clock where application time affects behavior. Preserve the established database time authority for lease and claim decisions; avoid sleep, use proper synchronization or polling utilities for asynchronous assertions, and do not depend on execution order.
- Cover boundaries and failure paths: null/empty inputs, rounding, currency, time zones and DST, pagination edges, concurrent updates, duplicate or reordered messages, and dependency failures.
- Start a bug fix with a failing regression test. Never delete or weaken a test to make a change pass. Coverage is a signal, not a goal.

## Code Reviews
- When a review is requested, read and follow docs/review.md relative to the repository root. If absent, state that and review using these standards.
- Prioritize findings by evidence. For each, give severity, location, the triggering scenario, the impact, and a proportionate fix.
- Separate defects, conditional risks, pre-existing issues, intentional unfinished work, and optional improvements.
- Do not report what formatters and static analysis already enforce. Do not pad the review with speculative or stylistic nitpicks.
- State review limitations (what was not read, run, or verified), and state explicitly when no actionable defects are found.

## Delivering Work
- Finish with a concise summary: what changed and why, how it was verified, assumptions made, risks, and follow-ups (including migration or deployment notes).
- Before declaring work done: it builds, relevant tests pass, new behavior is tested, contracts and data remain compatible, no unrelated changes slipped in, and no secrets or debug leftovers remain.
