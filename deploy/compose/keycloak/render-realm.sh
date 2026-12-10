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
base="${RAGIS_WEB_BASE_URL%/}"
template="$(< /opt/keycloak/data/realm-template/realm-ragis.json)"
mkdir -p /opt/keycloak/data/import
printf '%s\n' "${template//'${env.RAGIS_WEB_BASE_URL}'/$base}" > /opt/keycloak/data/import/realm-ragis.json
exec /opt/keycloak/bin/kc.sh "$@"
