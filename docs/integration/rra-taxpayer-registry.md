# Integration: RRA Taxpayer Registry (TIN lookup)

**Status: MOCK ONLY. No connection to RRA exists.**

## Interface
`rw.ragis.integration.TaxpayerRegistry#lookup(tin)` → `TaxpayerLookupResult(status, record, source)`;
`status` ∈ `FOUND | NOT_FOUND | UNAVAILABLE`; `source` always states provenance.

A `FOUND` result confirms a taxpayer record only — it is **not** evidence of accommodation licensing.

## Modes (`ragis.integrations.rra.taxpayer-registry.mode`)
| Mode | Behaviour |
|---|---|
| `mock` | Synthetic dataset `mock/rra-taxpayers-synthetic.json` (TINs `999000001–999000005`; `999999999` simulates an outage). Source `MOCK_RRA_SYNTHETIC`. Refused under the `prod` profile. |
| `disabled` (default) | Every lookup returns `UNAVAILABLE`; registration continues with manual entry flagged for review. |
| `live` | Refuses to start: adapter not yet implemented. |

Every call is logged in `integration.integration_logs` with outcome and latency; the TIN is stored only as a SHA-256 reference.

## Integration readiness checklist (live adapter)
- [ ] Data-sharing agreement / legal basis signed (RRA, ECH, supervising institution)
- [ ] API specification (endpoints, payloads, error codes, rate limits) received
- [ ] Authentication method agreed (mTLS / OAuth client credentials) and credentials issued via the secrets manager
- [ ] Test environment access with RRA-provided test TINs
- [ ] Field mapping and taxpayer-status semantics confirmed
- [ ] Timeouts, retries and circuit breaker configured; outage behaviour = `UNAVAILABLE`
- [ ] Contract tests against the RRA test environment pass
- [ ] Security review of the adapter completed
