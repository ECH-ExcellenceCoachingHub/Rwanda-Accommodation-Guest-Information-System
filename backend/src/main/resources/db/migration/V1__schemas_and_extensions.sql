-- RAGIS baseline: logical domains as PostgreSQL schemas.
-- Runs as the schema-owner role. ${appRole} is the least-privilege runtime role (created by the
-- DBA / infrastructure, never by the application); it receives explicit grants per table.

-- PostGIS is not a trusted extension: in managed environments the DBA pre-creates it.
CREATE EXTENSION IF NOT EXISTS postgis;

CREATE SCHEMA IF NOT EXISTS identity;       -- guest identity profiles, identifiers, verification
CREATE SCHEMA IF NOT EXISTS accommodation;  -- businesses, facilities, licences, facility staff
CREATE SCHEMA IF NOT EXISTS hotel_ops;      -- rooms, stays, room assignments, check-in/out events
CREATE SCHEMA IF NOT EXISTS institutional;  -- information requests, approvals, sharing records
CREATE SCHEMA IF NOT EXISTS reporting;      -- daily submissions, amendments
CREATE SCHEMA IF NOT EXISTS integration;    -- external integration logs and state
CREATE SCHEMA IF NOT EXISTS security;       -- security events, institutional access configuration
CREATE SCHEMA IF NOT EXISTS audit;          -- append-only audit trail

GRANT USAGE ON SCHEMA identity, accommodation, hotel_ops, institutional, reporting, integration, security, audit
    TO ${appRole};

-- Shared guard used by append-only tables.
CREATE FUNCTION audit.reject_modification() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'Table %.% is append-only; % is not permitted', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$;
