# Keycloak for the hosted RAGIS demo (Render). Production mode behind Render's TLS proxy, with the
# RAGIS realm imported on first start (existing realms are left untouched). Build context:
# deploy/compose/keycloak (the generated realm file). All secrets arrive as environment variables.
FROM quay.io/keycloak/keycloak:26.8.2 AS builder
ENV KC_DB=postgres \
    KC_HEALTH_ENABLED=true
RUN /opt/keycloak/bin/kc.sh build

FROM quay.io/keycloak/keycloak:26.8.2
COPY --from=builder /opt/keycloak/ /opt/keycloak/
COPY realm-ragis.json /opt/keycloak/data/realm-template/realm-ragis.json
COPY --chmod=755 render-realm.sh /opt/keycloak/bin/render-realm.sh
ENV KC_HTTP_ENABLED=true \
    KC_HTTP_PORT=8080 \
    KC_PROXY_HEADERS=xforwarded
EXPOSE 8080
ENTRYPOINT ["/opt/keycloak/bin/render-realm.sh"]
CMD ["start", "--optimized", "--import-realm"]
