#!/bin/bash
# Writes the RAGIS realm into Keycloak's import directory with the web application's base URL, then
# starts Keycloak with the given arguments. Keycloak substitutes ${env.*} placeholders in secrets
# but not inside redirect URIs, so those are filled in here.
set -euo pipefail
: "${RAGIS_WEB_BASE_URL:?RAGIS_WEB_BASE_URL is required (e.g. https://ragis-web.onrender.com)}"
case "$RAGIS_WEB_BASE_URL" in
  http://*|https://*) ;;
  *) echo "RAGIS_WEB_BASE_URL must start with http:// or https://" >&2; exit 1 ;;
esac
# Validate the database URL without ever printing it (it could contain a password).
if [ -n "${KC_DB_URL:-}" ]; then
  # Tolerate whitespace, line breaks and surrounding quotes pasted into the dashboard.
  KC_DB_URL="$(printf '%s' "$KC_DB_URL" | tr -d '\r\n')"
  KC_DB_URL="${KC_DB_URL#"${KC_DB_URL%%[![:space:]]*}"}"
  KC_DB_URL="${KC_DB_URL%"${KC_DB_URL##*[![:space:]]}"}"
  KC_DB_URL="${KC_DB_URL#[\"\']}"; KC_DB_URL="${KC_DB_URL%[\"\']}"
  export KC_DB_URL
  case "$KC_DB_URL" in
    jdbc:postgresql://*) ;;
    *)
      scheme="${KC_DB_URL%%://*}"
      [ "$scheme" = "$KC_DB_URL" ] && scheme="(no ://)"
      echo "KC_DB_URL must look like jdbc:postgresql://<host>/keycloak?sslmode=require; it starts with '${scheme:0:20}' (rest not shown)." >&2
      exit 1 ;;
  esac
  case "$KC_DB_URL" in
    *@*) echo "KC_DB_URL must not contain credentials; set KC_DB_USERNAME and KC_DB_PASSWORD instead (value not shown)." >&2; exit 1 ;;
    *-pooler.*) echo "KC_DB_URL must use the direct database host (without -pooler); Keycloak needs session-level locks." >&2; exit 1 ;;
  esac
fi
base="${RAGIS_WEB_BASE_URL%/}"
template="$(< /opt/keycloak/data/realm-template/realm-ragis.json)"
mkdir -p /opt/keycloak/data/import
printf '%s\n' "${template//'${env.RAGIS_WEB_BASE_URL}'/$base}" > /opt/keycloak/data/import/realm-ragis.json
exec /opt/keycloak/bin/kc.sh "$@"
