-- Hotel operations: room inventory and stays (check-in, room changes, check-out).
-- Time integrity is enforced by the database with exclusion constraints over generated
-- tstzrange periods; open periods (no end yet) extend to infinity.

-- btree_gist lets exclusion constraints combine equality on uuid with range overlap.
-- Trusted extension (PostgreSQL 13+): the schema owner may create it.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Room inventory ---------------------------------------------------------------------------
CREATE TABLE hotel_ops.room_categories
(
    id            uuid PRIMARY KEY,
    facility_id   uuid         NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    name          varchar(100) NOT NULL,
    description   varchar(500),
    max_occupancy integer      NOT NULL CHECK (max_occupancy BETWEEN 1 AND 20),
    active        boolean      NOT NULL,
    created_at    timestamptz  NOT NULL,
    created_by    varchar(64)  NOT NULL,
    version       bigint       NOT NULL
);
CREATE UNIQUE INDEX room_categories_name_uq ON hotel_ops.room_categories (facility_id, lower(name));

CREATE TABLE hotel_ops.rooms
(
    id            uuid PRIMARY KEY,
    facility_id   uuid        NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    category_id   uuid        NOT NULL REFERENCES hotel_ops.room_categories (id),
    room_number   varchar(16) NOT NULL,
    floor         varchar(16),
    max_occupancy integer     NOT NULL CHECK (max_occupancy BETWEEN 1 AND 20),
    status        varchar(32) NOT NULL CHECK (status IN ('AVAILABLE', 'OUT_OF_SERVICE', 'RETIRED')),
    created_at    timestamptz NOT NULL,
    created_by    varchar(64) NOT NULL,
    updated_at    timestamptz NOT NULL,
    updated_by    varchar(64) NOT NULL,
    version       bigint      NOT NULL
);
CREATE UNIQUE INDEX rooms_number_uq ON hotel_ops.rooms (facility_id, upper(room_number));

-- Stays ------------------------------------------------------------------------------------
CREATE TABLE hotel_ops.stays
(
    id                      uuid PRIMARY KEY,
    facility_id             uuid        NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    guest_id                uuid        NOT NULL REFERENCES identity.guests (id),
    status                  varchar(16) NOT NULL CHECK (status IN ('IN_HOUSE', 'CHECKED_OUT', 'VOIDED')),
    purpose                 varchar(32) NOT NULL CHECK (purpose IN
        ('TOURISM', 'BUSINESS', 'CONFERENCE', 'VISITING_FAMILY', 'TRANSIT', 'OTHER')),
    checked_in_at           timestamptz NOT NULL,
    check_in_recorded_at    timestamptz NOT NULL,
    late_entry              boolean     NOT NULL,
    expected_check_out_date date        NOT NULL,
    checked_out_at          timestamptz,
    check_out_recorded_at   timestamptz,
    checked_in_by           varchar(64) NOT NULL,
    checked_out_by          varchar(64),
    void_reason             varchar(500),
    voided_by               varchar(64),
    voided_at               timestamptz,
    version                 bigint      NOT NULL,
    period                  tstzrange GENERATED ALWAYS AS (tstzrange(checked_in_at, checked_out_at, '[)')) STORED,
    CHECK (checked_out_at IS NULL OR checked_out_at > checked_in_at),
    CHECK (status <> 'IN_HOUSE' OR (checked_out_at IS NULL AND voided_at IS NULL)),
    CHECK (status <> 'CHECKED_OUT' OR (checked_out_at IS NOT NULL AND voided_at IS NULL)),
    CHECK (status <> 'VOIDED' OR (voided_at IS NOT NULL AND void_reason IS NOT NULL)),
    -- A guest cannot be in two stays at the same facility at the same time.
    CONSTRAINT stays_no_overlap_per_guest EXCLUDE USING gist
        (facility_id WITH =, guest_id WITH =, period WITH &&) WHERE (status <> 'VOIDED')
);
CREATE INDEX stays_facility_status_idx ON hotel_ops.stays (facility_id, status);
CREATE INDEX stays_guest_idx ON hotel_ops.stays (guest_id);
CREATE INDEX stays_period_idx ON hotel_ops.stays USING gist (facility_id, period);

CREATE TABLE hotel_ops.room_assignments
(
    id            uuid PRIMARY KEY,
    stay_id       uuid        NOT NULL REFERENCES hotel_ops.stays (id),
    room_id       uuid        NOT NULL REFERENCES hotel_ops.rooms (id),
    started_at    timestamptz NOT NULL,
    ended_at      timestamptz,
    change_reason varchar(500),
    assigned_by   varchar(64) NOT NULL,
    voided        boolean     NOT NULL,
    period        tstzrange GENERATED ALWAYS AS (tstzrange(started_at, ended_at, '[)')) STORED,
    CHECK (ended_at IS NULL OR ended_at > started_at),
    -- A stay occupies exactly one room at any moment.
    CONSTRAINT room_assignments_no_overlap_per_stay EXCLUDE USING gist
        (stay_id WITH =, period WITH &&) WHERE (NOT voided)
);
CREATE INDEX room_assignments_room_open_idx ON hotel_ops.room_assignments (room_id) WHERE ended_at IS NULL AND NOT voided;
CREATE INDEX room_assignments_stay_idx ON hotel_ops.room_assignments (stay_id, started_at);

-- No DELETE: stays are voided with a reason, never removed.
GRANT SELECT, INSERT, UPDATE ON hotel_ops.room_categories, hotel_ops.rooms, hotel_ops.stays,
    hotel_ops.room_assignments TO ${appRole};
