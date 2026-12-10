# Development Standards

## General
* Small, reviewed merge requests. `main` is protected; CI must be green (build, tests, modularity, scans).
* No placeholder code presented as complete; a feature is done only per the Definition of Done ([PROJECT_PLAN.md](PROJECT_PLAN.md)).
* Synthetic data only. Mock adapters and synthetic records are visibly labelled (`MOCK_*` sources, "SYNTHETIC … (TEST DATA)" names).
* Unclear requirement → write the assumption in [docs/architecture/assumptions.md](docs/architecture/assumptions.md) and make the behaviour configurable.

## Backend (Java 25, Spring Boot 4)
* Modules are direct sub-packages of `rw.ragis`; only the top-level package is public API, everything else lives in `internal`. `ModularityTests` must pass.
* Layering inside a module: `internal.domain` (entities, repositories, invariants) → `internal.app` (transactions, authorization policy, audit) → `internal.web` (DTOs, validation, mapping).
* Controllers never return entities. Requests are records with Jakarta Validation; responses are records.
* Every mutating service method is `@Transactional` and records an audit entry in the same transaction (`AuditRecorder.record`). Denials use `recordIndependently`.
* Authorization: coarse `@PreAuthorize` on the endpoint **and** the module's access policy in the service. Out-of-scope reads → `NotFoundException`.
* Errors: throw `NotFoundException`, `ConflictException`, `BusinessRuleException`, `ForbiddenException` with stable `code`s; never leak internal details.
* Identifiers: UUIDv7 via `Ids.newId()`. Times: `Instant` / `timestamptz` (UTC). Business dates use `Africa/Kigali`.
* Optimistic locking (`@Version`) on mutable aggregates; clients send `version` on update.
* Sorting only via `SortPolicy` allow-lists. Pagination max 100.
* Logging: no personal data, no identity document numbers, no TINs, no tokens. Use the correlation id.

## Database
* Every change is a Flyway migration (`V<n>__description.sql`); never edit an applied migration.
* Grants are explicit per table to `${appRole}`; no DELETE on business tables; history tables are append-only via triggers.
* Use constraints (FK, CHECK, UNIQUE, exclusion) to enforce invariants, not only application code.
* `ddl-auto=validate`: entities must match migrations.

## Tests
* Unit tests `*Test` (Surefire), integration tests `*IT` (Failsafe, Testcontainers PostGIS, app runs as `ragis_app`).
* Every authorization rule gets a negative test. Every workflow in §19 of the brief gets an IT.

## Frontend (when started)
* Next.js App Router, TypeScript strict, Tailwind, accessible components (WCAG 2.1 AA), API client generated from OpenAPI.
* Every screen handles loading, empty, error, success, validation and permission-denied states.
* No authorization decisions in the browser beyond hiding unavailable actions; the API is the authority.
