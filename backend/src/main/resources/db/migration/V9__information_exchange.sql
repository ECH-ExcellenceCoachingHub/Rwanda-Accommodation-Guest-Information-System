-- Institutional information exchange (master prompt section 10).
--
-- Institutions obtain guest or stay-level data only through a request that states purpose and
-- legal basis and is approved by an authorised reviewer (never the requester). Approved data is
-- delivered to the requester until the request expires; every delivery is logged. Requests,
-- decisions and the access log are never deleted; decisions and access entries are append-only.

CREATE TABLE institutional.information_requests
(
    id                     uuid PRIMARY KEY,
    reference              varchar(20)  NOT NULL UNIQUE,
    category               varchar(32)  NOT NULL CHECK (category IN ('GUEST_STAY_HISTORY', 'FACILITY_STAY_RECORDS')),
    status                 varchar(16)  NOT NULL CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    requester_subject      varchar(64)  NOT NULL,
    requester_username     varchar(128),
    requester_institution  varchar(16)  NOT NULL CHECK (requester_institution IN ('RNP', 'RRA')),
    requester_province     varchar(64),
    requester_district     varchar(64),
    purpose                varchar(2000) NOT NULL CHECK (length(btrim(purpose)) >= 20),
    legal_basis            varchar(300)  NOT NULL CHECK (length(btrim(legal_basis)) >= 3),
    -- Subject: an identity document (encrypted, with blind index) or a facility.
    subject_document_type  varchar(24),
    subject_issuing_country varchar(3),
    subject_document_enc   text,
    subject_document_last4 varchar(4),
    subject_document_index varchar(64),
    subject_facility_id    uuid REFERENCES accommodation.accommodation_facilities (id),
    period_from            date         NOT NULL,
    period_to              date         NOT NULL,
    submitted_at           timestamptz  NOT NULL,
    review_deadline        timestamptz  NOT NULL,
    decided_at             timestamptz,
    decided_by             varchar(64),
    valid_until            timestamptz,
    -- Facilities the approval covers: 'ALL' or comma-separated district codes of the reviewer's scope.
    approved_scope         varchar(400),
    version                bigint       NOT NULL,
    CHECK (period_to >= period_from),
    CHECK ((category = 'GUEST_STAY_HISTORY') = (subject_document_index IS NOT NULL)),
    CHECK ((category = 'FACILITY_STAY_RECORDS') = (subject_facility_id IS NOT NULL)),
    CHECK ((status = 'APPROVED') = (valid_until IS NOT NULL)),
    CHECK (status = 'SUBMITTED' OR status = 'WITHDRAWN' OR decided_by IS NOT NULL),
    CHECK (decided_by IS NULL OR decided_by <> requester_subject)
);
CREATE INDEX information_requests_requester_idx ON institutional.information_requests (requester_subject, submitted_at);
CREATE INDEX information_requests_queue_idx ON institutional.information_requests (status, category, submitted_at);

CREATE TABLE institutional.information_request_decisions
(
    id           uuid PRIMARY KEY,
    request_id   uuid         NOT NULL REFERENCES institutional.information_requests (id),
    decision     varchar(16)  NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED', 'WITHDRAWN')),
    note         varchar(1000),
    decided_by   varchar(64)  NOT NULL,
    decided_by_username varchar(128),
    decided_at   timestamptz  NOT NULL
);
CREATE INDEX information_request_decisions_idx ON institutional.information_request_decisions (request_id, decided_at);

CREATE TABLE institutional.information_access_log
(
    id               uuid PRIMARY KEY,
    request_id       uuid        NOT NULL REFERENCES institutional.information_requests (id),
    accessed_by      varchar(64) NOT NULL,
    accessed_by_username varchar(128),
    accessed_at      timestamptz NOT NULL,
    records_returned integer     NOT NULL CHECK (records_returned >= 0)
);
CREATE INDEX information_access_log_idx ON institutional.information_access_log (request_id, accessed_at);

CREATE TRIGGER information_request_decisions_append_only
    BEFORE UPDATE OR DELETE ON institutional.information_request_decisions
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();
CREATE TRIGGER information_access_log_append_only
    BEFORE UPDATE OR DELETE ON institutional.information_access_log
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();

GRANT SELECT, INSERT, UPDATE ON institutional.information_requests TO ${appRole};
GRANT SELECT, INSERT ON institutional.information_request_decisions, institutional.information_access_log TO ${appRole};
