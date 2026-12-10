-- Guest identity.
-- One record per identity document (type + issuing country + number), shared by all facilities.
-- The document number and contact details are encrypted by the application (AES-256-GCM, keys
-- outside the database); the database only sees ciphertext, the last four characters for masked
-- display, and a keyed blind index (HMAC-SHA-256) used for exact-match duplicate detection.
-- Names, date of birth, sex and nationality stay in clear for search and statistics and are
-- protected by access control (docs/architecture/assumptions.md, A-09).

CREATE TABLE identity.guests
(
    id                    uuid PRIMARY KEY,
    document_type         varchar(32)  NOT NULL CHECK (document_type IN
        ('NATIONAL_ID', 'PASSPORT', 'REFUGEE_ID', 'RESIDENCE_PERMIT')),
    issuing_country       varchar(3)   NOT NULL CHECK (issuing_country ~ '^[A-Z]{3}$'),
    document_number_enc   text         NOT NULL,
    document_number_last4 varchar(4)   NOT NULL,
    document_blind_index  varchar(64)  NOT NULL UNIQUE CHECK (document_blind_index ~ '^[0-9a-f]{64}$'),
    given_names           varchar(150) NOT NULL,
    surname               varchar(150) NOT NULL,
    date_of_birth         date         NOT NULL CHECK (date_of_birth >= DATE '1900-01-01'),
    sex                   varchar(16)  NOT NULL CHECK (sex IN ('FEMALE', 'MALE', 'UNSPECIFIED')),
    nationality           varchar(3)   NOT NULL CHECK (nationality ~ '^[A-Z]{3}$'),
    phone_enc             text,
    email_enc             text,
    verification_status   varchar(32)  NOT NULL CHECK (verification_status IN
        ('UNVERIFIED', 'VERIFIED', 'MISMATCH', 'NOT_FOUND')),
    verification_source   varchar(64),
    verified_at           timestamptz,
    created_at            timestamptz  NOT NULL,
    created_by            varchar(64)  NOT NULL,
    updated_at            timestamptz  NOT NULL,
    updated_by            varchar(64)  NOT NULL,
    version               bigint       NOT NULL,
    CHECK ((verification_status = 'VERIFIED') = (verified_at IS NOT NULL))
);
CREATE INDEX guests_surname_idx ON identity.guests (lower(surname));

-- Which facilities have registered a guest. Hotel users only ever see guests linked to a facility
-- they are assigned to.
CREATE TABLE identity.facility_guests
(
    id              uuid PRIMARY KEY,
    facility_id     uuid        NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    guest_id        uuid        NOT NULL REFERENCES identity.guests (id),
    first_linked_at timestamptz NOT NULL,
    first_linked_by varchar(64) NOT NULL,
    last_linked_at  timestamptz NOT NULL,
    UNIQUE (facility_id, guest_id)
);
CREATE INDEX facility_guests_guest_idx ON identity.facility_guests (guest_id);

-- Every verification attempt against an identity provider (append-only).
CREATE TABLE identity.identity_verifications
(
    id           uuid PRIMARY KEY,
    guest_id     uuid        NOT NULL REFERENCES identity.guests (id),
    facility_id  uuid REFERENCES accommodation.accommodation_facilities (id),
    provider     varchar(32) NOT NULL,
    outcome      varchar(32) NOT NULL CHECK (outcome IN
        ('VERIFIED', 'MISMATCH', 'NOT_FOUND', 'UNAVAILABLE', 'NOT_SUPPORTED')),
    source       varchar(64) NOT NULL,
    requested_by varchar(64) NOT NULL,
    requested_at timestamptz NOT NULL
);
CREATE INDEX identity_verifications_guest_idx ON identity.identity_verifications (guest_id, requested_at);

CREATE TRIGGER identity_verifications_append_only
    BEFORE UPDATE OR DELETE ON identity.identity_verifications
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();

-- No DELETE: guest records are removed only by the retention process (to be implemented with
-- its own role and audit, docs/operations/data-retention.md).
GRANT SELECT, INSERT, UPDATE ON identity.guests, identity.facility_guests TO ${appRole};
GRANT SELECT, INSERT ON identity.identity_verifications TO ${appRole};
