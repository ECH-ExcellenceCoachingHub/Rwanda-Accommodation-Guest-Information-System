# Security Standards

Reference: OWASP ASVS 4.0.3 (target Level 2; Level 3 for identity and information-exchange
functions). Compliance with Rwanda Law No. 058/2021 on the protection of personal data and
privacy is subject to institutional legal review. **No security certification is claimed**;
independent assessment is required before production.

## Mandatory rules
1. No secrets in source control. Local secrets live in the gitignored `deploy/compose/.env`; deployed environments use a secrets manager / Kubernetes secrets backed by the government KMS.
2. Missing secrets fail startup (no default passwords anywhere).
3. Authentication only via OIDC (authorization code + PKCE). The password grant is disabled. MFA (TOTP) is required for all staff accounts.
4. All authorization is enforced in the backend: RBAC + ABAC (facility assignment, jurisdiction, institution). The frontend is never trusted.
5. Least privilege everywhere: database runtime role without DELETE on business tables; audit tables INSERT/SELECT only; platform administrators have no guest-data access.
6. Every access to sensitive data and every state change produces an audit entry; denials are audited and raised as security events.
7. Personal identifiers (national ID, passport numbers) are encrypted at field level and indexed only through keyed hashes (blind index). They never appear in logs, URLs, error messages or analytics exports.
8. Mock integrations are labelled and refuse to run under the `prod` profile; live adapters refuse to start until authorised.
9. Input validation on every request (Bean Validation + domain rules); parameterised SQL only; sort/filter fields allow-listed.
10. Error responses are RFC 9457 problems with a correlation id; no stack traces or SQL.
11. TLS for all traffic outside a pod; HSTS at the ingress; strict security headers on the API (`default-src 'none'`, no referrer).
12. Dependencies and container images are scanned in CI; critical findings block the pipeline.

## Security review checklist for every merge request
- [ ] New endpoint has a role check **and** a policy check, plus negative tests.
- [ ] New data access is audited (action, resource, outcome) without personal data in `details`.
- [ ] No personal data or identifiers added to logs.
- [ ] Migrations include explicit grants; no DELETE granted.
- [ ] Out-of-scope access returns 404, not 403, for resource reads.

Threat model and detailed design: [docs/security/](docs/security/).
