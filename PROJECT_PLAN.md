# RAGIS Project Plan

## Approach

Progressive delivery in six stages. A module is only "Complete" when it meets the Definition of
Done (backend, migrations, frontend, documented API, enforced permissions, audit events,
validation, passing tests, error states, documentation). Status is tracked in [TASKS.md](TASKS.md).

## Roadmap

| Stage | Scope | Exit criteria |
|---|---|---|
| **1. Inspection & planning** | Repository review, architecture, standards, task list | Documents in place, toolchain verified ✅ |
| **2. Foundation** | Backend skeleton, DB roles/migrations, OIDC resource server, ABAC primitives, error handling, audit framework, OpenAPI, Compose stack; frontend skeleton with OIDC login | Backend ✅ verified end-to-end with real Keycloak tokens; **frontend outstanding** |
| **3. Core business modules** | 1 Accommodation registry ✅ (backend) · 2 Guest identity · 3 Identity-verification adapters · 4 Rooms · 5 Stays · 6 QR registration · 7 Hotel operations · 8 Daily reporting | Workflows 1–13 of the master prompt pass as automated tests |
| **4. Institutional modules** | RNP portal · RRA portal · institutional permissions · information exchange · tax intelligence · national analytics | Workflows 14–17 pass; human-review workflow for discrepancies |
| **5. Integration & infrastructure** | Gateway, Kafka (where justified), Camel adapters, Helm charts, monitoring, backup/DR | Staging deployment from GitLab CI; restore test passed |
| **6. Testing & hardening** | Security review (OWASP ASVS L2 target), k6 load tests, UAT, documentation set | Independent security assessment scheduled (not self-certified) |

## Immediate next steps (in order)

1. **Frontend foundation** — Next.js + TypeScript + Tailwind app with the BFF/OIDC session,
   design system (green/navy), app shell for the five portals, typed API client generated from
   OpenAPI, and the Hotel portal facility screens on top of the existing registry API.
2. **Guest identity module** (`identity` schema): guest profiles, encrypted/tokenised
   identifiers (envelope encryption + HMAC blind index for duplicate detection), verification
   states, verification-provider port with a labelled mock.
3. **Rooms and stays** with overlap prevention (PostgreSQL exclusion constraints on
   `tstzrange`), room-night calculation across room changes.

## External dependencies (blocking production, not development)

See the risk & dependency register in [TASKS.md](TASKS.md#risk-and-dependency-register).
