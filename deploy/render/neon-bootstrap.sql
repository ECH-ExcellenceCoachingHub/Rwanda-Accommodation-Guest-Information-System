-- One-time setup of a Neon project for RAGIS. Run it in the Neon SQL editor (or psql) connected to
-- the RAGIS database as the project owner (e.g. neondb_owner). Replace the two placeholder passwords
-- with strong random values first (for example: openssl rand -base64 24) and keep them only in
-- Render's environment settings. Never commit real passwords.
--
-- ragis_app : least-privilege runtime role of the API. Flyway (running as the owner) grants it only
--             the table rights it needs; audit and history tables are INSERT/SELECT only.
-- keycloak  : owner of the separate Keycloak database.

CREATE ROLE ragis_app LOGIN PASSWORD 'REPLACE_WITH_APP_PASSWORD';
GRANT CONNECT ON DATABASE neondb TO ragis_app;

CREATE ROLE keycloak LOGIN PASSWORD 'REPLACE_WITH_KEYCLOAK_PASSWORD';
-- PostgreSQL 16+: to create a database owned by another role you must be able to SET ROLE to it.
GRANT keycloak TO CURRENT_USER WITH SET TRUE;
CREATE DATABASE keycloak OWNER keycloak;

-- Extensions used by the migrations (Flyway also runs CREATE EXTENSION IF NOT EXISTS).
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS btree_gist;
