-- Audit trail: append-only. The app role may INSERT and SELECT only; triggers additionally reject
-- UPDATE, DELETE and TRUNCATE for every role (including the owner). Retention is handled by
-- an approved archival procedure (docs/operations/data-retention.md), not by row deletion.
CREATE TABLE audit.audit_logs
(
    id                uuid PRIMARY KEY,
    seq               bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
    occurred_at       timestamptz  NOT NULL,
    actor_subject     varchar(64),
    actor_username    varchar(128),
    actor_institution varchar(16),
    actor_roles       varchar(256),
    action            varchar(64)  NOT NULL,
    resource_type     varchar(64)  NOT NULL,
    resource_id       varchar(64),
    facility_id       uuid,
    outcome           varchar(16)  NOT NULL CHECK (outcome IN ('SUCCESS', 'DENIED', 'FAILURE')),
    correlation_id    varchar(64),
    client_ip         varchar(45),
    request_path      varchar(255),
    details           jsonb        NOT NULL DEFAULT '{}'::jsonb,
    entry_hash        char(64)     NOT NULL
);
CREATE INDEX audit_logs_occurred_at_idx ON audit.audit_logs (occurred_at);
CREATE INDEX audit_logs_resource_idx ON audit.audit_logs (resource_type, resource_id);
CREATE INDEX audit_logs_actor_idx ON audit.audit_logs (actor_subject, occurred_at);
CREATE INDEX audit_logs_facility_idx ON audit.audit_logs (facility_id, occurred_at) WHERE facility_id IS NOT NULL;

CREATE TRIGGER audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit.audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();
CREATE TRIGGER audit_logs_no_truncate
    BEFORE TRUNCATE ON audit.audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION audit.reject_modification();

GRANT SELECT, INSERT ON audit.audit_logs TO ${appRole};

-- Security events (authentication failures, access denials) for SIEM / security monitoring.
CREATE TABLE security.security_events
(
    id                uuid PRIMARY KEY,
    occurred_at       timestamptz NOT NULL,
    event_type        varchar(32) NOT NULL,
    severity          varchar(8)  NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    actor_subject     varchar(64),
    actor_institution varchar(16),
    client_ip         varchar(45),
    request_path      varchar(255),
    correlation_id    varchar(64),
    detail            varchar(500)
);
CREATE INDEX security_events_occurred_at_idx ON security.security_events (occurred_at);
CREATE INDEX security_events_type_idx ON security.security_events (event_type, occurred_at);

CREATE TRIGGER security_events_append_only
    BEFORE UPDATE OR DELETE ON security.security_events
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();
CREATE TRIGGER security_events_no_truncate
    BEFORE TRUNCATE ON security.security_events
    FOR EACH STATEMENT EXECUTE FUNCTION audit.reject_modification();

GRANT SELECT, INSERT ON security.security_events TO ${appRole};

-- External integration calls. subject_ref_hash is a SHA-256 of the looked-up key (never the key).
CREATE TABLE integration.integration_logs
(
    id               uuid PRIMARY KEY,
    occurred_at      timestamptz NOT NULL,
    provider         varchar(64) NOT NULL,
    mode             varchar(16) NOT NULL,
    operation        varchar(64) NOT NULL,
    outcome          varchar(32) NOT NULL,
    duration_ms      bigint      NOT NULL CHECK (duration_ms >= 0),
    subject_ref_hash char(64),
    error_type       varchar(128),
    correlation_id   varchar(64)
);
CREATE INDEX integration_logs_provider_idx ON integration.integration_logs (provider, occurred_at);

GRANT SELECT, INSERT ON integration.integration_logs TO ${appRole};
