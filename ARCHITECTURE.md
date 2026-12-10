# RAGIS Architecture

This is the architecture overview. Detailed documents live under [docs/](docs/); significant
decisions are recorded as ADRs in [docs/architecture/decisions/](docs/architecture/decisions/).

## 1. Context

```mermaid
flowchart LR
  guest([Guest<br/>smartphone browser]) -->|QR link| web
  hotel([Hotel staff]) --> web
  rnp([RNP officers]) --> web
  rra([RRA analysts]) --> web
  admin([Platform administrators]) --> web
  web[RAGIS Web<br/>Next.js portals + BFF] -->|OIDC| iam[Keycloak / Government IAM]
  web -->|REST /api/v1, bearer JWT| api[RAGIS API<br/>Spring Boot modular monolith]
  api --> pg[(PostgreSQL + PostGIS)]
  api --> redis[(Redis)]
  api -.->|future| kafka[[Kafka]]
  api -.->|adapters; mock today| gov[NIDA / DGIE / RRA services]
  api --> s3[(S3-compatible<br/>private object storage)]
  api --> obs[Prometheus / OpenTelemetry / central logging]
```

* **One API, five portals.** All portals (Guest, Hotel, RNP, RRA, Central Administration) are
  served by one Next.js application acting as a Backend-for-Frontend: it holds OIDC sessions
  server-side and calls the API with the user's access token. Browsers never receive API tokens.
* **The API trusts only validated tokens** from the configured issuer for audience `ragis-api`.
  Every authorization decision is made in the backend.

## 2. Backend: modular monolith

Spring Boot 4.2, Java 25 (LTS), Spring Modulith verifies module boundaries in CI
(`ModularityTests`). Each direct sub-package of `rw.ragis` is a module; its top-level package
is its public API and `internal` sub-packages are private.

| Module | Responsibility | Status |
|---|---|---|
| `shared` | IDs (UUIDv7), error types, paging, hashing. No business logic. | Implemented |
| `platform` | Correlation IDs, RFC 9457 error handling, OpenAPI | Implemented |
| `security` | JWT → `RagisPrincipal` (institution, roles, jurisdiction); role/institution consistency | Implemented |
| `audit` | Append-only audit log, security events, auditor query API | Implemented |
| `integration` | External-system ports and adapters (taxpayer registry mock), integration logs | Partial (TIN only) |
| `accommodation` | Businesses, facilities, licences, status lifecycle, facility staff (ABAC scope) | Implemented |
| `identity` | Guest identity profiles, protected identifiers, verification providers | Not started |
| `hotelops` | Rooms, stays, room assignments, check-in/out | Not started |
| `registration` | QR registration tokens and guest self-registration sessions | Not started |
| `reporting` | Daily submissions, amendments | Not started |
| `institutional` | RNP/RRA information requests, approvals, sharing records | Not started |
| `taxintel` | Occupancy/room-night analytics, discrepancy indicators, human review | Not started |
| `notification` | In-app and outbound notifications | Not started |

Allowed dependencies (current): `accommodation → integration, audit, security, shared`;
`security → audit, shared`; `platform → audit, shared`; `integration → shared`;
`audit → shared`. Cycles are rejected by the build.

Module communication rules: synchronous calls go through a module's public API; cross-module
side effects will use Spring application events (transactional outbox via Spring Modulith event
publication) and, where a consumer is outside the process, Kafka. No module touches another
module's tables or repositories.

## 3. Authorization model (RBAC + ABAC)

1. **Authentication** — Keycloak (or the approved government IAM), OIDC authorization code +
   PKCE, MFA (TOTP) required for all staff users. Access tokens: 5 minutes.
2. **Institution consistency** — the admin-managed `institution` claim must match each role's
   institution; mismatching roles are discarded (fail closed).
3. **RBAC** — coarse `@PreAuthorize` role checks on endpoints.
4. **ABAC** — module policies (e.g. `FacilityAccessPolicy`) decide per resource:
   hotel users → only facilities with an active staff assignment; RNP users → only facilities in
   their jurisdiction claim (none if unset, `NATIONAL` must be explicit); verification →
   configured verifier role **and** jurisdiction.
5. **Out-of-scope reads return 404**, indistinguishable from "does not exist", and are audited
   as `DENIED`.
6. **Platform administrators have no access to guest personal data** by design.

Full design: [docs/security/authentication-authorization.md](docs/security/authentication-authorization.md).

## 4. Data

PostgreSQL 17 + PostGIS, one schema per domain (`identity`, `accommodation`, `hotel_ops`,
`institutional`, `reporting`, `integration`, `security`, `audit`). Flyway migrates as the
schema owner; the application connects as `ragis_app`, which has no DELETE on business tables and
only INSERT/SELECT on audit tables (plus triggers that block UPDATE/DELETE/TRUNCATE for every role).
UUIDv7 keys, UTC `timestamptz`, optimistic locking. See [docs/database/](docs/database/).

## 5. Deployment

Containers on Kubernetes in the government data centre, separate environments (dev, integration,
staging/UAT, production, DR), GitLab CI/CD, Prometheus/Grafana/OpenTelemetry, centralised logs.
Infrastructure specifics of the data centre are **not assumed**; templates are parameterised.
See [docs/infrastructure/](docs/infrastructure/).
