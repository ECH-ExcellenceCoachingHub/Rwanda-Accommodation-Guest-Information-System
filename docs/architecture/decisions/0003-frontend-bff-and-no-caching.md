# ADR 0003 — Web frontend as a backend-for-frontend, without caching session-derived data

**Status:** accepted (2026-12-07)

**Context.** The five portals handle personal and institutional data. Tokens held in the browser
(local storage, readable cookies) are exposed to XSS and browser extensions, and a server-side cache
shared between requests risks serving one user's data to another.

**Decision.**

* The Next.js app is a confidential OIDC client (authorization code + PKCE, `state` and `nonce`)
  and acts as a backend-for-frontend. Access, refresh and ID tokens stay on the server, in Redis,
  encrypted with AES-256-GCM. The browser holds only an opaque, random, HttpOnly, SameSite=Lax
  session cookie; Redis keys are the SHA-256 of that value.
* Sessions have an idle timeout (30 min) and an absolute lifetime (10 h). Token refresh is
  serialised per session with a Redis lock.
* All API calls are made server-side (server components, server actions) with the user's own
  access token. The RAGIS API makes every authorization decision; the UI hides controls the user
  cannot use but is never the control.
* Mutations are server actions (POST, Origin-checked by Next.js) or POST route handlers with an
  explicit Origin check (sign-out). `Referrer-Policy: same-origin` keeps that Origin header present.
* `cacheComponents` is off and no `"use cache"` is used: every authenticated page renders per
  request. After a mutation the page is re-rendered with `refresh()`.
* The Content-Security-Policy is set at runtime by `src/proxy.ts`, because `form-action` must allow
  the identity provider's origin (sign-out redirects there) and that differs per environment.

**Consequences.** Every page view costs an API round-trip; acceptable for operational portals and
revisited only with measurements. Redis becomes required for the web tier (sessions are lost if it
is flushed: users sign in again). The CSP still allows inline scripts; moving to nonce-based
`strict-dynamic` is a hardening follow-up (Stage 6).
