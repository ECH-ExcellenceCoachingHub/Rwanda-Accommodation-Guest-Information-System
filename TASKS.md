# RAGIS Tasks and Development Status

Legend: **Not started · In progress · Implemented** (code exists) **· Tested** (automated tests
pass) **· Reviewed** (independent review done) **· Complete** (meets the full Definition of Done,
including frontend and documentation).

_Last updated: 2026-12-10._

## Module status

| Area | Backend | DB migrations | Frontend | Tests | Status |
|---|---|---|---|---|---|
| Local dev stack (Compose, Keycloak realm, MFA) | — | — | — | Manually verified | Implemented |
| Backend foundation (security, errors, correlation, OpenAPI) | ✅ | V1 | — | Unit + IT | Tested |
| Audit framework (append-only log, security events) | ✅ | V2 | — | IT (immutability, role grants) | Tested |
| Integration: RRA taxpayer registry | Mock + fail-closed live/prod guard | V2 (logs) | — | Unit + IT | Tested (**mock only**) |
| Accommodation registry (businesses, facilities, licences, lifecycle, staff) | ✅ | V3 | ✅ Hotel, RNP, RRA, Admin screens | Unit + IT + e2e (Playwright, real Keycloak) | Tested — awaiting independent review before Complete |
| Frontend foundation (Next.js BFF, OIDC + PKCE, encrypted Redis sessions, CSP, design system) | — | — | ✅ | Unit (Vitest) + e2e | Tested |
| Guest identity & verification (encrypted identifiers, blind index, NIDA/DGIE adapters, rate limits) | ✅ | V4 | ✅ Hotel portal (register, search, verify, correct, contact) | Unit + IT + e2e | Tested (**mock verification only**) — awaiting independent review |
| Rooms, stays, check-in/out (inventory, categories, occupancy, room changes, time corrections, void, room-nights) | ✅ | V5 (exclusion constraints) | ✅ Hotel portal (front desk, check-in, stay detail, rooms) | Unit + IT + e2e | Tested — awaiting independent review |
| QR self-registration + guest portal (signed revocable QR, sessions, reception queue) | ✅ | V7 | ✅ Guest portal (mobile) + hotel QR/arrivals screens | Unit + IT + e2e | Tested — awaiting independent review |
| Daily reporting (computed figures, submit once, amendments, RNP compliance) | ✅ | V8 | ✅ Hotel reports + RNP compliance | IT + e2e | Tested — awaiting independent review |
| RNP portal / RRA portal | Registry, reporting compliance, information requests, tax intelligence | | ✅ | IT + e2e | Tested (see limitations) |
| Information exchange (requests, configurable workflow, expiring delivery, access log) | ✅ | V9 | ✅ RNP, RRA, auditor screens | IT + e2e | Tested — awaiting independent review |
| Tax intelligence (derived vs reported vs declared, indicators, two-person review) | ✅ | V10 | ✅ RRA screens | Unit + IT + e2e | Tested (**illustrative declarations only**) |
| Central administration | Partial (audit query API) | | Audit log viewer, registry | e2e (auditor vs admin) | In progress |
| Kubernetes/Helm, GitLab CI | CI (backend + frontend checks, scans, images) + Dockerfiles | | | | In progress |

## Master-prompt workflow coverage (§19)

| # | Workflow | Status |
|---|---|---|
| 1 | Register a new accommodation facility | Tested (API); UI implemented (e2e covers licence submission and verification) |
| 2 | Retrieve business information via mock TIN integration | Tested (API); UI implemented, labelled synthetic |
| 3 | Register a guest with an identity document, detect duplicates | Tested (API + UI e2e) |
| 4 | Verify identity against national services | Tested against labelled synthetic mocks only (no live NIDA/DGIE) |
| 5–8 | Rooms, check-in, room change, check-out, void, room-night calculation | Tested (API + UI e2e) |
| 9–10 | Guest QR self-registration; reception acceptance | Tested (API + UI e2e) |
| 11–13 | Generate, submit and amend daily reports | Tested (API + UI e2e) |
| 14 | RNP search of guest stays | Tested, only through an approved information request (no free search, A-19) |
| 15 | RRA views occupancy information | Tested (tax intelligence, counts only) |
| 16 | Submit and approve an institutional information request | Tested (API + UI e2e) |
| 17 | Unauthorized users cannot access restricted information | Tested for the registry at API and UI level (hotel isolation, jurisdiction, cross-portal denial, auditor-only audit log) |

## Backlog (prioritised)

1. Audit sealing: periodic hash chain over committed audit rows with external anchoring.
2. MFA assurance check in the API (require `acr`/`amr` from the MFA flow), once Keycloak
   step-up/LoA mapping is configured.
3. Keycloak user provisioning flow for facility staff (today: staff are linked by OIDC subject).
4. Helm charts, environment overlays, backup/restore runbooks, k6 baselines.
5. Nonce-based CSP (`strict-dynamic`) replacing `'unsafe-inline'` scripts (ADR 0003).
6. Accessibility audit (WCAG 2.2 AA) with automated axe checks in the e2e suite.
7. Personal-data key management: KMS integration, re-encryption and blind-index re-indexing jobs.

## Known limitations (current)

* Facility staff are assigned by OIDC subject (UUID) — there is no user directory lookup yet (backlog 3).
* E2E tests run against the local stack only; they are not part of CI (they need Keycloak with the synthetic realm).
* Guest portal: no document scanning/OCR (A-17); the privacy notice is a draft pending legal review.
* Group registrations (one booking for several guests) are not modelled; each guest is registered and checked in separately.
* Notifications (e-mail/SMS, e.g. overdue reports or pending requests) are not implemented; queues and dashboards show pending work.
* Guest identity: verification uses synthetic mocks only; a wrongly typed document number creates a separate record that only the retention process can remove.
* Stays: a guest group (several guests sharing a room) is recorded as separate stays; there is no booking/reservation model (out of scope for registration).
* Stays: times can be corrected by the manager within 72 hours (A-16); older corrections need platform support, for which there is no tool yet. A checked-out stay cannot be reopened.
* Rate limits fail open when Redis is unreachable (A-15); configure `RAGIS_RATE_LIMIT_FAIL_OPEN=false` where availability matters less than enumeration protection.
* Blind-index key rotation needs a re-indexing job (not yet implemented), see ADR 0004.
* Audit rows carry per-row integrity hashes; cross-row tamper evidence (sealing) is not yet implemented.
* Province/district codes follow NISR numbering but must be confirmed against the official reference (A-07).
* The API does not yet verify that the token was issued after an MFA step; MFA is enforced by the realm.

## Risk and dependency register

| ID | Risk / dependency | Impact | Mitigation | Owner |
|---|---|---|---|---|
| D-01 | RRA taxpayer registry API specification, credentials, data-sharing agreement | Live TIN lookup impossible | Port + labelled mock; `live` mode refuses to start | RRA / ECH |
| D-02 | NIDA national-ID verification service access | No official ID verification | Provider interface + mock; manual entries never shown as verified | NIDA / ECH |
| D-03 | DGIE passport / immigration verification | As above for foreign guests | As above | DGIE / ECH |
| D-04 | Facility licensing authority and verification procedure | Who may activate facilities | Configurable `verifier-roles` (default RNP_SUPERVISOR) — assumption A-01 | RNP / RDB / ECH |
| D-05 | Inter-institutional information-exchange agreement (RNP↔RRA) | Approval workflow content | Configurable workflow engine; no unrestricted browsing | RNP / RRA |
| D-06 | Government data-centre specifications (K8s, storage, HSM/KMS, network) | Deployment design | Parameterised templates; sizing document with assumptions | Government ICT |
| D-07 | Legal review under Law No. 058/2021 (data protection) | Retention periods, consent texts, lawful basis | Retention configurable; texts externalised; DPIA to be produced | Institutions' legal teams / NCSA |
| R-01 | Over-broad institutional access | Privacy breach | ABAC + jurisdiction, fail-closed defaults, audited denials | ECH |
| R-02 | Sensitive identifiers leaking to logs | Privacy breach | Hash references only, no identifiers in logs, review checklist | ECH |
| R-03 | Intermittent connectivity at facilities | Missed registrations | Offline drafts design (encrypted, minimal, explicit pending state) | ECH |
| R-04 | Occupancy data misused as tax liability proof | Unfair accusations | Explicit provenance labels; human review mandatory; no automatic findings | RRA / ECH |
