# Hosting RAGIS on Render with Neon PostgreSQL

This deploys a **hosted demonstration** of RAGIS with synthetic data. It runs the `demo` Spring
profile: production-style runtime, but with the clearly labelled synthetic NIDA/DGIE/RRA mocks and the
synthetic seed facility, because no authorised government interfaces exist. **Do not enter real
personal data.** A real deployment uses the `prod` profile (which refuses every mock) on
government-approved infrastructure.

## Architecture on Render

| Render service | Type | Plan (suggested) | Purpose |
|---|---|---|---|
| `ragis-web` | Web service (Docker, `frontend/Dockerfile`) | Starter | The only entry point for users: web app and BFF |
| `ragis-auth` | Web service (Docker, `deploy/render/keycloak.Dockerfile`) | Standard (≈1 GB RAM) | Keycloak sign-in with MFA |
| `ragis-api` | **Private** service (Docker, `backend/Dockerfile`) | Standard (≈1 GB RAM) | API; reachable only from `ragis-web` on the private network |
| `ragis-redis` | Key Value | Starter | Web sessions and rate-limit counters; private network only |
| Neon | External PostgreSQL 16/17 | — | Databases `neondb` (RAGIS) and `keycloak` |

Everything is described in [`render.yaml`](../../render.yaml) (a Render Blueprint). Plans are
suggestions; Spring Boot and Keycloak do not run reliably in 512 MB.

## 1. Prepare Neon (once)

1. Create a Neon project (region close to your Render region, e.g. Frankfurt with Render Frankfurt).
2. In **Connection details**, choose the **direct** connection (host without `-pooler`). Flyway
   migrations need session-level locks, which Neon's transaction pooler does not provide.
3. Open the **SQL editor** on database `neondb`, paste [`deploy/render/neon-bootstrap.sql`](../../deploy/render/neon-bootstrap.sql),
   replace the two placeholder passwords with strong random values, and run it. It creates the
   least-privilege `ragis_app` role, the `keycloak` role and database, and the PostGIS and btree_gist
   extensions.

Keep the connection string and passwords out of chat, e-mail and the repository: they go only into
Render's environment settings.

> **Project `shy-dust-22044903` (branch `production`) is already prepared**: the roles, the `keycloak`
> database and the extensions exist, migrations V1–V10 and the synthetic seed have been applied, and the
> generated passwords for `ragis_app` and `keycloak` are in the git-ignored file `.env.neon-roles` on the
> developer machine. Skip step 3 for that project.

**Shortcut for `ragis-api`:** instead of `RAGIS_DB_URL`, `RAGIS_DB_OWNER_USER` and
`RAGIS_DB_OWNER_PASSWORD`, you may set `RAGIS_DATABASE_URL` to Neon's direct connection string
(`postgresql://neondb_owner:…@ep-….neon.tech/neondb?sslmode=require`); the API derives the three
values from it. Explicit values always take precedence.

## 2. Create the Blueprint on Render

1. Push this repository to GitHub or GitLab (Render deploys from a Git repository).
2. Render dashboard → **New → Blueprint** → select the repository. Render reads `render.yaml`.
3. Render asks for every value marked `sync: false`. Service URLs are `https://<service>.onrender.com`
   unless the name is taken; check the names Render shows and use them below.

| Service | Variable | Value |
|---|---|---|
| ragis-api | `RAGIS_DB_URL` | `jdbc:postgresql://<neon-direct-host>/neondb?sslmode=require` |
| ragis-api | `RAGIS_DB_OWNER_USER` / `RAGIS_DB_OWNER_PASSWORD` | Neon project owner (e.g. `neondb_owner`) and its password |
| ragis-api | `RAGIS_APP_DB_PASSWORD` | the `ragis_app` password from step 1 |
| ragis-api | `RAGIS_OIDC_ISSUER_URI` | `https://<ragis-auth host>/realms/ragis` |
| ragis-auth | `KC_DB_URL` | `jdbc:postgresql://<neon-direct-host>/keycloak?sslmode=require` (JDBC format; direct endpoint, not `-pooler`; omit `channel_binding=require` — the JDBC driver rejects it) |
| ragis-auth | `KC_DB_PASSWORD` | the `keycloak` password from step 1 |
| ragis-auth | `KC_HOSTNAME` | `https://<ragis-auth host>` |
| ragis-auth | `RAGIS_WEB_BASE_URL` | `https://<ragis-web host>` |
| ragis-auth | `RAGIS_TEST_USER_PASSWORD` | password for the synthetic demo users (long, random) |
| ragis-auth | `RAGIS_TEST_OTP_SECRET` | base32 TOTP secret for the demo users, e.g. `python -c "import base64,os;print(base64.b32encode(os.urandom(20)).decode())"` |
| ragis-web | `APP_BASE_URL` | `https://<ragis-web host>` |
| ragis-web | `OIDC_ISSUER` | `https://<ragis-auth host>/realms/ragis` |

Generated automatically (random 256-bit, base64): the OIDC client secrets (shared between Keycloak
and the web app through the `ragis-oidc-clients` group), the personal-data encryption and blind-index
keys, the QR signing key, the web session key and the Keycloak admin password.

**Back up the personal-data keys and QR signing key** (Render → ragis-api → Environment) in your
password manager: if they are lost, encrypted data in the database cannot be read and printed QR codes
stop working.

## 3. First start

* `ragis-auth` imports the RAGIS realm on its first start (`render-realm.sh` fills in
  `RAGIS_WEB_BASE_URL`); later restarts keep the realm as it is in the database.
* `ragis-api` runs the Flyway migrations V1–V10 and the synthetic seed as the Neon owner, then
  connects as `ragis_app`.
* Open `https://<ragis-web host>`, choose **Staff sign in**, and use a demo user (`hotel.manager`,
  `hotel.receptionist`, `rnp.officer`, `rnp.supervisor`, `rra.analyst`, `rra.supervisor`,
  `security.auditor`, `platform.admin`) with `RAGIS_TEST_USER_PASSWORD` and a TOTP code from an
  authenticator app set up with `RAGIS_TEST_OTP_SECRET`.

## 4. Things to know

* **Changing the web URL later:** update `RAGIS_WEB_BASE_URL` and `APP_BASE_URL`, then change the
  `ragis-web` client's redirect URIs in the Keycloak admin console (the realm is imported only once).
* **Neon scale-to-zero:** the first request after an idle period can take a few seconds while Neon
  wakes up. Disable autosuspend on the Neon branch if this matters for demonstrations.
* **Keycloak admin console:** `https://<ragis-auth host>/admin`, user `kcadmin`, password from
  `KC_BOOTSTRAP_ADMIN_PASSWORD`. Create a permanent admin user and remove the bootstrap admin after
  the first login.
* **Demo users are synthetic but can sign in:** anyone with the demo password and TOTP secret can.
  Share them only with the people evaluating the system, and rotate them after demonstrations.
* **Not on Render:** Kafka, MinIO, Prometheus and Grafana from the local compose stack are optional and
  not deployed. Render's own logs and metrics replace the observability stack for the demo.
