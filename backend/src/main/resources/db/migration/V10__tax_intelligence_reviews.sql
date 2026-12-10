-- Tax intelligence (master prompt section 11): human review of potential discrepancy indicators.
--
-- Indicators are computed on demand and are never findings. A review snapshots the figures an
-- analyst looked at, collects notes, and ends with an outcome proposed by one RRA officer and
-- confirmed by an RRA supervisor (a different person): only that confirmed outcome is a verified
-- finding. Notes are append-only; reviews are never deleted.

CREATE SCHEMA IF NOT EXISTS tax_intel;
GRANT USAGE ON SCHEMA tax_intel TO ${appRole};

CREATE TABLE tax_intel.reviews
(
    id                     uuid PRIMARY KEY,
    reference              varchar(20)  NOT NULL UNIQUE,
    business_id            uuid         NOT NULL REFERENCES accommodation.businesses (id),
    period                 varchar(7)   NOT NULL CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    indicators             varchar(200) NOT NULL,
    -- Snapshot of the figures when the review was opened; each source kept apart.
    derived_room_nights    bigint       NOT NULL CHECK (derived_room_nights >= 0),
    reported_room_nights   bigint       NOT NULL CHECK (reported_room_nights >= 0),
    reporting_coverage_pct integer      NOT NULL CHECK (reporting_coverage_pct BETWEEN 0 AND 100),
    declared_room_nights   bigint,
    declaration_source     varchar(64)  NOT NULL,
    status                 varchar(16)  NOT NULL CHECK (status IN ('OPEN', 'PROPOSED', 'CLOSED')),
    proposed_outcome       varchar(32),
    outcome                varchar(32),
    opened_by              varchar(64)  NOT NULL,
    opened_at              timestamptz  NOT NULL,
    proposed_by            varchar(64),
    proposed_at            timestamptz,
    closed_by              varchar(64),
    closed_at              timestamptz,
    version                bigint       NOT NULL,
    CHECK (proposed_outcome IS NULL OR proposed_outcome IN ('NO_ISSUE', 'EXPLAINED', 'DISCREPANCY_CONFIRMED', 'REFERRED')),
    CHECK (outcome IS NULL OR outcome IN ('NO_ISSUE', 'EXPLAINED', 'DISCREPANCY_CONFIRMED', 'REFERRED')),
    CHECK ((status = 'CLOSED') = (outcome IS NOT NULL AND closed_by IS NOT NULL)),
    CHECK (status = 'OPEN' OR proposed_by IS NOT NULL),
    CHECK (closed_by IS NULL OR closed_by <> proposed_by)
);
-- One active review per business and month.
CREATE UNIQUE INDEX reviews_one_active ON tax_intel.reviews (business_id, period) WHERE status <> 'CLOSED';

CREATE TABLE tax_intel.review_notes
(
    id         uuid PRIMARY KEY,
    review_id  uuid          NOT NULL REFERENCES tax_intel.reviews (id),
    kind       varchar(16)   NOT NULL CHECK (kind IN ('NOTE', 'PROPOSAL', 'DECISION')),
    body       varchar(2000) NOT NULL CHECK (length(btrim(body)) >= 3),
    author     varchar(64)   NOT NULL,
    author_username varchar(128),
    created_at timestamptz   NOT NULL
);
CREATE INDEX review_notes_review_idx ON tax_intel.review_notes (review_id, created_at);
CREATE TRIGGER review_notes_append_only
    BEFORE UPDATE OR DELETE ON tax_intel.review_notes
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();

GRANT SELECT, INSERT, UPDATE ON tax_intel.reviews TO ${appRole};
GRANT SELECT, INSERT ON tax_intel.review_notes TO ${appRole};
