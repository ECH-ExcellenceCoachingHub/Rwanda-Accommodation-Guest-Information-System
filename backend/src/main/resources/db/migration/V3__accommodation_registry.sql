-- Accommodation facility registry.
-- A business (taxpayer) owns one or more facilities (premises); each facility has its own RAGIS
-- Facility ID, location, licences, status history and staff assignments.

-- Administrative reference data -------------------------------------------------------------
-- Province/district codes follow the NISR numbering. To be confirmed against the official NISR
-- reference during institutional review (docs/architecture/assumptions.md, A-07).
CREATE TABLE accommodation.provinces
(
    code varchar(2)  PRIMARY KEY,
    name varchar(64) NOT NULL UNIQUE
);

CREATE TABLE accommodation.districts
(
    code          varchar(4)  PRIMARY KEY,
    name          varchar(64) NOT NULL UNIQUE,
    province_code varchar(2)  NOT NULL REFERENCES accommodation.provinces (code)
);

INSERT INTO accommodation.provinces (code, name)
VALUES ('1', 'Kigali City'), ('2', 'Southern'), ('3', 'Western'), ('4', 'Northern'), ('5', 'Eastern');

INSERT INTO accommodation.districts (code, name, province_code)
VALUES ('11', 'Nyarugenge', '1'), ('12', 'Gasabo', '1'), ('13', 'Kicukiro', '1'),
       ('21', 'Nyanza', '2'), ('22', 'Gisagara', '2'), ('23', 'Nyaruguru', '2'), ('24', 'Huye', '2'),
       ('25', 'Nyamagabe', '2'), ('26', 'Ruhango', '2'), ('27', 'Muhanga', '2'), ('28', 'Kamonyi', '2'),
       ('31', 'Karongi', '3'), ('32', 'Rutsiro', '3'), ('33', 'Rubavu', '3'), ('34', 'Nyabihu', '3'),
       ('35', 'Ngororero', '3'), ('36', 'Rusizi', '3'), ('37', 'Nyamasheke', '3'),
       ('41', 'Rulindo', '4'), ('42', 'Gakenke', '4'), ('43', 'Musanze', '4'), ('44', 'Burera', '4'),
       ('45', 'Gicumbi', '4'),
       ('51', 'Rwamagana', '5'), ('52', 'Nyagatare', '5'), ('53', 'Gatsibo', '5'), ('54', 'Kayonza', '5'),
       ('55', 'Kirehe', '5'), ('56', 'Ngoma', '5'), ('57', 'Bugesera', '5');

CREATE TABLE accommodation.facility_categories
(
    code          varchar(32)  PRIMARY KEY,
    name          varchar(128) NOT NULL,
    description   varchar(512),
    active        boolean      NOT NULL DEFAULT true,
    display_order integer      NOT NULL DEFAULT 0
);

INSERT INTO accommodation.facility_categories (code, name, description, display_order)
VALUES ('HOTEL', 'Hotel', 'Hotel offering rooms and services to guests.', 10),
       ('LODGE', 'Lodge', 'Lodge, typically in tourism or nature areas.', 20),
       ('GUESTHOUSE', 'Guesthouse', 'Guesthouse or similar small accommodation.', 30),
       ('MOTEL', 'Motel', 'Motel.', 40),
       ('SERVICED_APARTMENT', 'Serviced apartment', 'Furnished apartments let with services.', 50),
       ('OTHER_LICENSED', 'Other licensed accommodation', 'Other legally recognized accommodation.', 90);

-- Businesses (taxpayers) ----------------------------------------------------------------------
CREATE TABLE accommodation.businesses
(
    id                      uuid PRIMARY KEY,
    tin                     varchar(9)   NOT NULL UNIQUE CHECK (tin ~ '^[0-9]{9}$'),
    legal_name              varchar(255) NOT NULL,
    trading_name            varchar(255),
    tin_verification_status varchar(32)  NOT NULL CHECK (tin_verification_status IN
        ('REGISTRY_MATCHED', 'NOT_FOUND_IN_REGISTRY', 'REGISTRY_UNAVAILABLE')),
    registry_source         varchar(64)  NOT NULL,
    registry_taxpayer_status varchar(32),
    registry_checked_at     timestamptz  NOT NULL,
    contact_email           varchar(254),
    contact_phone           varchar(32),
    postal_address          varchar(255),
    created_at              timestamptz  NOT NULL,
    created_by              varchar(64)  NOT NULL,
    updated_at              timestamptz  NOT NULL,
    updated_by              varchar(64)  NOT NULL,
    version                 bigint       NOT NULL
);
CREATE INDEX businesses_legal_name_idx ON accommodation.businesses (lower(legal_name));

-- Users entitled to act for a business (e.g. register additional premises).
CREATE TABLE accommodation.business_representatives
(
    id           uuid PRIMARY KEY,
    business_id  uuid        NOT NULL REFERENCES accommodation.businesses (id),
    user_subject varchar(64) NOT NULL,
    active       boolean     NOT NULL,
    granted_at   timestamptz NOT NULL,
    granted_by   varchar(64) NOT NULL,
    UNIQUE (business_id, user_subject)
);
CREATE INDEX business_representatives_subject_idx ON accommodation.business_representatives (user_subject) WHERE active;

-- Facilities ----------------------------------------------------------------------------------
CREATE SEQUENCE accommodation.facility_code_seq START 1;

CREATE TABLE accommodation.accommodation_facilities
(
    id                    uuid PRIMARY KEY,
    facility_code         varchar(16)  NOT NULL UNIQUE,
    business_id           uuid         NOT NULL REFERENCES accommodation.businesses (id),
    category_code         varchar(32)  NOT NULL REFERENCES accommodation.facility_categories (code),
    name                  varchar(200) NOT NULL,
    district_code         varchar(4)   NOT NULL REFERENCES accommodation.districts (code),
    sector                varchar(64)  NOT NULL,
    cell                  varchar(64),
    street_address        varchar(255),
    latitude              numeric(9, 6) CHECK (latitude BETWEEN -90 AND 90),
    longitude             numeric(9, 6) CHECK (longitude BETWEEN -180 AND 180),
    location              geography(Point, 4326) GENERATED ALWAYS AS (
        CASE WHEN latitude IS NOT NULL AND longitude IS NOT NULL
             THEN ST_SetSRID(ST_MakePoint(longitude::float8, latitude::float8), 4326)::geography END) STORED,
    declared_room_count   integer      NOT NULL CHECK (declared_room_count > 0),
    declared_bed_capacity integer      NOT NULL CHECK (declared_bed_capacity > 0),
    manager_name          varchar(200) NOT NULL,
    manager_phone         varchar(32)  NOT NULL,
    manager_email         varchar(254),
    status                varchar(32)  NOT NULL CHECK (status IN
        ('PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'REJECTED', 'CLOSED')),
    created_at            timestamptz  NOT NULL,
    created_by            varchar(64)  NOT NULL,
    updated_at            timestamptz  NOT NULL,
    updated_by            varchar(64)  NOT NULL,
    version               bigint       NOT NULL,
    CHECK ((latitude IS NULL) = (longitude IS NULL))
);
CREATE INDEX facilities_business_idx ON accommodation.accommodation_facilities (business_id);
CREATE INDEX facilities_district_status_idx ON accommodation.accommodation_facilities (district_code, status);
CREATE INDEX facilities_name_idx ON accommodation.accommodation_facilities (lower(name));
CREATE INDEX facilities_location_idx ON accommodation.accommodation_facilities USING gist (location);

-- Operating licences / verification records --------------------------------------------------
CREATE TABLE accommodation.facility_licenses
(
    id                  uuid PRIMARY KEY,
    facility_id         uuid         NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    license_type        varchar(64)  NOT NULL,
    license_number      varchar(64)  NOT NULL,
    issuing_authority   varchar(128) NOT NULL,
    issued_on           date         NOT NULL,
    expires_on          date,
    verification_status varchar(32)  NOT NULL CHECK (verification_status IN
        ('PENDING_VERIFICATION', 'VERIFIED', 'REJECTED')),
    verification_note   varchar(1000),
    verified_by         varchar(64),
    verified_at         timestamptz,
    submitted_by        varchar(64)  NOT NULL,
    submitted_at        timestamptz  NOT NULL,
    version             bigint       NOT NULL,
    CHECK (expires_on IS NULL OR expires_on >= issued_on),
    UNIQUE (facility_id, issuing_authority, license_number)
);
CREATE INDEX facility_licenses_facility_idx ON accommodation.facility_licenses (facility_id);

-- Status history (append-only) ---------------------------------------------------------------
CREATE TABLE accommodation.facility_status_history
(
    id                     uuid PRIMARY KEY,
    facility_id            uuid          NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    from_status            varchar(32),
    to_status              varchar(32)   NOT NULL,
    reason                 varchar(1000) NOT NULL,
    changed_by             varchar(64)   NOT NULL,
    changed_by_institution varchar(16),
    changed_at             timestamptz   NOT NULL
);
CREATE INDEX facility_status_history_facility_idx ON accommodation.facility_status_history (facility_id, changed_at);

CREATE TRIGGER facility_status_history_append_only
    BEFORE UPDATE OR DELETE ON accommodation.facility_status_history
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();

-- Facility staff (ABAC scope for hotel users) -------------------------------------------------
CREATE TABLE accommodation.facility_users
(
    id            uuid PRIMARY KEY,
    facility_id   uuid         NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    user_subject  varchar(64)  NOT NULL,
    display_name  varchar(200) NOT NULL,
    facility_role varchar(32)  NOT NULL CHECK (facility_role IN ('FACILITY_MANAGER', 'RECEPTIONIST')),
    active        boolean      NOT NULL,
    granted_by    varchar(64)  NOT NULL,
    granted_at    timestamptz  NOT NULL,
    revoked_by    varchar(64),
    revoked_at    timestamptz,
    version       bigint       NOT NULL,
    CHECK (active OR revoked_at IS NOT NULL)
);
CREATE UNIQUE INDEX facility_users_active_uq ON accommodation.facility_users (facility_id, user_subject) WHERE active;
CREATE INDEX facility_users_subject_idx ON accommodation.facility_users (user_subject) WHERE active;

-- Grants: no DELETE anywhere - historical registry records are never silently removed.
GRANT SELECT ON accommodation.provinces, accommodation.districts, accommodation.facility_categories TO ${appRole};
GRANT SELECT, INSERT, UPDATE ON accommodation.businesses, accommodation.business_representatives,
    accommodation.accommodation_facilities, accommodation.facility_licenses, accommodation.facility_users
    TO ${appRole};
GRANT SELECT, INSERT ON accommodation.facility_status_history TO ${appRole};
GRANT USAGE ON SEQUENCE accommodation.facility_code_seq TO ${appRole};
