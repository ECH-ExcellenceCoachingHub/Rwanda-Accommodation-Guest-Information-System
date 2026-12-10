# Integration: National identity verification (NIDA, DGIE)

**Status: MOCK ONLY. No connection to NIDA or DGIE exists.**

## Interface
`rw.ragis.integration.IdentityVerifier#verify(request)` → `IdentityVerificationResult(outcome, provider, source)`;
`outcome` ∈ `VERIFIED | MISMATCH | NOT_FOUND | UNAVAILABLE | NOT_SUPPORTED`; `source` always states provenance.

The request carries the document (type, issuing country, normalized number), names and date of
birth. The service answers whether they match; it never returns the authoritative record
(data minimisation). Requests carry an opaque `subjectReference` (keyed blind index) for log
correlation; the document number is never logged.

## Routing (assumption A-10)
| Document | Service |
|---|---|
| `NATIONAL_ID`, issued by `RWA` | NIDA |
| `PASSPORT` (any country), `RESIDENCE_PERMIT` issued by `RWA` | DGIE |
| Anything else (refugee IDs, foreign national IDs) | none — `NOT_SUPPORTED`, guest stays unverified |

## Modes (`ragis.integrations.identity.nida.mode`, `ragis.integrations.identity.dgie.mode`)
| Mode | Behaviour |
|---|---|
| `mock` | Synthetic datasets `mock/nida-identities-synthetic.json` (numbers `9990000000000001–4`; `9999999999999999` simulates an outage) and `mock/dgie-documents-synthetic.json` (`SYN…` numbers; `SYNUNAVAIL` simulates an outage). Sources `MOCK_NIDA_SYNTHETIC` / `MOCK_DGIE_SYNTHETIC`, labelled as synthetic in the API and UI. Refused under the `prod` profile. |
| `disabled` (default) | Every request returns `UNAVAILABLE`; guests are registered unverified. |
| `live` | Refuses to start: adapters not yet implemented (dependencies D-02, D-03). |

Calls run outside database transactions. Every call is logged in `integration.integration_logs`
(provider, mode, outcome, latency; subject only as a hash of the blind-index reference).

## How results are used
* Only `VERIFIED` from a service marks a record verified; manually entered details are `UNVERIFIED`.
* `MISMATCH` / `NOT_FOUND` flag the record; staff can correct typing errors (unverified records only).
* `UNAVAILABLE` / `NOT_SUPPORTED` never overwrite an earlier definite outcome.
* Results from a mock are labelled "synthetic — not an official verification" wherever shown.

## Integration readiness checklist (each live adapter)
- [ ] Legal basis and data-sharing agreement (NIDA / DGIE, ECH, supervising institution; Law No. 058/2021)
- [ ] API specification (matching semantics, error codes, rate limits) received
- [ ] Authentication (mTLS / OAuth client credentials) with credentials in the secrets manager
- [ ] Test environment with provider-issued test identities
- [ ] Confirmation that the service answers match/no-match without returning personal data, or a documented, approved exception
- [ ] Timeouts, retries, circuit breaker; outage = `UNAVAILABLE`
- [ ] Contract tests against the provider test environment
- [ ] Security review of the adapter
