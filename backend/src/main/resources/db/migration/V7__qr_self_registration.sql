-- QR self-registration (master prompt section 8, guest portal).
--
-- A registration link identifies one facility; the QR code carries a signed token for it. A
-- guest who scans it opens a short registration session and submits their details, which wait,
-- encrypted, for reception to check against the physical document. Only reception creates the
-- guest record (and triggers identity verification). Personal data of submissions that are not
-- accepted is cleared once they are closed; the rows themselves stay as history.

CREATE TABLE identity.registration_links
(
    id            uuid PRIMARY KEY,
    facility_id   uuid         NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    status        varchar(16)  NOT NULL CHECK (status IN ('ACTIVE', 'REVOKED')),
    created_at    timestamptz  NOT NULL,
    created_by    varchar(64)  NOT NULL,
    revoked_at    timestamptz,
    revoked_by    varchar(64),
    revoke_reason varchar(300),
    version       bigint       NOT NULL,
    CHECK ((status = 'REVOKED') = (revoked_at IS NOT NULL))
);
-- One live QR per facility: regeneration revokes the previous link first.
CREATE UNIQUE INDEX registration_links_one_active ON identity.registration_links (facility_id) WHERE status = 'ACTIVE';

CREATE TABLE identity.registration_sessions
(
    id              uuid PRIMARY KEY,
    link_id         uuid        NOT NULL REFERENCES identity.registration_links (id),
    facility_id     uuid        NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    secret_hash     varchar(64) NOT NULL CHECK (secret_hash ~ '^[0-9a-f]{64}$'),
    created_at      timestamptz NOT NULL,
    expires_at      timestamptz NOT NULL,
    submitted_at    timestamptz,
    CHECK (expires_at > created_at)
);
CREATE INDEX registration_sessions_link_idx ON identity.registration_sessions (link_id, created_at);

CREATE TABLE identity.self_registrations
(
    id                  uuid PRIMARY KEY,
    reference           varchar(16)  NOT NULL UNIQUE,
    facility_id         uuid         NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    link_id             uuid         NOT NULL REFERENCES identity.registration_links (id),
    session_id          uuid         NOT NULL UNIQUE REFERENCES identity.registration_sessions (id),
    status              varchar(16)  NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED')),
    -- Submitted details: all encrypted (AES-256-GCM bound to the row); cleared when closed.
    payload_enc         text,
    document_type       varchar(24)  CHECK (document_type IN ('NATIONAL_ID', 'PASSPORT', 'REFUGEE_ID', 'RESIDENCE_PERMIT')),
    consent_version     varchar(16)  NOT NULL,
    submitted_at        timestamptz  NOT NULL,
    expires_at          timestamptz  NOT NULL,
    status_secret_hash  varchar(64)  NOT NULL CHECK (status_secret_hash ~ '^[0-9a-f]{64}$'),
    guest_id            uuid REFERENCES identity.guests (id),
    decided_at          timestamptz,
    decided_by          varchar(64),
    decision_reason     varchar(300),
    personal_data_cleared_at timestamptz,
    version             bigint       NOT NULL,
    CHECK ((status = 'PENDING') = (decided_at IS NULL)),
    CHECK (status <> 'ACCEPTED' OR guest_id IS NOT NULL),
    CHECK (status = 'PENDING' OR payload_enc IS NULL)
);
CREATE INDEX self_registrations_queue_idx ON identity.self_registrations (facility_id, status, submitted_at);

GRANT SELECT, INSERT, UPDATE ON identity.registration_links, identity.registration_sessions,
    identity.self_registrations TO ${appRole};
