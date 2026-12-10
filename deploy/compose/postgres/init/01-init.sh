#!/bin/bash
# Runs once, on first initialisation of the local PostgreSQL volume.
# - ragis_owner (POSTGRES_USER) owns schemas and runs Flyway migrations.
# - ragis_app is the least-privilege runtime role; it receives DML grants in Flyway
#   migrations (audit tables are INSERT/SELECT only).
# - keycloak gets its own database.
set -euo pipefail
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-SQL
  CREATE ROLE ${RAGIS_APP_DB_USER} LOGIN PASSWORD '${RAGIS_APP_DB_PASSWORD}';
  GRANT CONNECT ON DATABASE ${POSTGRES_DB} TO ${RAGIS_APP_DB_USER};
  CREATE ROLE keycloak LOGIN PASSWORD '${KEYCLOAK_DB_PASSWORD}';
  CREATE DATABASE keycloak OWNER keycloak;
SQL
