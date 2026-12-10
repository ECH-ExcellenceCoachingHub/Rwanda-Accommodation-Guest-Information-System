# ADR 0002 — Audit entries written in the business transaction

**Status:** accepted (2026-12-07)

**Decision.** `AuditRecorder.record` requires an existing transaction (`MANDATORY`) so the audit
row commits or rolls back with the change it describes. Denials and failures use
`recordIndependently` (`REQUIRES_NEW`) so they persist even though the request fails.
Audit tables are append-only (grants + triggers for every role). Each row carries a SHA-256
integrity hash; periodic hash-chain sealing with external anchoring is a planned follow-up.

**Consequence.** An unavailable audit store makes sensitive operations fail rather than proceed unaudited.
