# ADR 0001 — Modular monolith with Spring Modulith

**Status:** accepted (2026-12-07)

**Context.** RAGIS has many domains (registry, identity, stays, reporting, institutional
exchange, tax intelligence) but one team, one database cluster and strong transactional
coupling between stays, room assignments and audit. The brief forbids unnecessary microservices
but requires future extractability.

**Decision.** One Spring Boot deployable. Each domain is a Spring Modulith module (`rw.ragis.<module>`)
with a public API package and private `internal` packages, one PostgreSQL schema per domain, and
no cross-module repository access. `ModularityTests` fails the build on boundary violations or cycles.

**Consequences.** Simple operations and ACID transactions now; candidate extractions later
(e.g. `taxintel` analytics, `integration` adapters) along existing module and schema boundaries,
using events instead of in-process calls.
