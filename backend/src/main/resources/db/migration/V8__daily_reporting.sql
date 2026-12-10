-- Daily reporting (master prompt section 9).
--
-- A facility reports each Rwanda calendar day once. The figures are computed from the individual
-- stay and guest records, which remain the source of truth; a report is a reviewed, submitted
-- snapshot of them. Later changes (late entries, corrections) are submitted as amendments: every
-- revision is kept, append-only. One report per facility and day prevents duplicate submissions.

CREATE TABLE reporting.daily_reports
(
    id                 uuid PRIMARY KEY,
    facility_id        uuid        NOT NULL REFERENCES accommodation.accommodation_facilities (id),
    report_date        date        NOT NULL,
    status             varchar(16) NOT NULL CHECK (status IN ('SUBMITTED', 'AMENDED')),
    current_revision   integer     NOT NULL CHECK (current_revision >= 1),
    first_submitted_at timestamptz NOT NULL,
    first_submitted_by varchar(64) NOT NULL,
    submitted_late     boolean     NOT NULL,
    last_submitted_at  timestamptz NOT NULL,
    version            bigint      NOT NULL,
    CONSTRAINT daily_reports_one_per_day UNIQUE (facility_id, report_date),
    CHECK ((status = 'SUBMITTED') = (current_revision = 1))
);
CREATE INDEX daily_reports_date_idx ON reporting.daily_reports (report_date, facility_id);

CREATE TABLE reporting.daily_report_revisions
(
    id                      uuid PRIMARY KEY,
    report_id               uuid        NOT NULL REFERENCES reporting.daily_reports (id),
    revision                integer     NOT NULL CHECK (revision >= 1),
    new_registrations       integer     NOT NULL CHECK (new_registrations >= 0),
    check_ins               integer     NOT NULL CHECK (check_ins >= 0),
    check_outs              integer     NOT NULL CHECK (check_outs >= 0),
    active_stays            integer     NOT NULL CHECK (active_stays >= 0),
    occupied_rooms          integer     NOT NULL CHECK (occupied_rooms >= 0),
    available_rooms         integer     NOT NULL CHECK (available_rooms >= 0),
    room_nights             integer     NOT NULL CHECK (room_nights >= 0),
    cancelled_stays         integer     NOT NULL CHECK (cancelled_stays >= 0),
    corrections             integer     NOT NULL CHECK (corrections >= 0),
    outstanding_verifications integer   NOT NULL CHECK (outstanding_verifications >= 0),
    note                    varchar(500),
    submitted_by            varchar(64) NOT NULL,
    submitted_at            timestamptz NOT NULL,
    CONSTRAINT daily_report_revisions_unique UNIQUE (report_id, revision),
    CHECK (revision = 1 OR length(btrim(coalesce(note, ''))) >= 5)
);

CREATE TRIGGER daily_report_revisions_append_only
    BEFORE UPDATE OR DELETE ON reporting.daily_report_revisions
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();

GRANT SELECT, INSERT, UPDATE ON reporting.daily_reports TO ${appRole};
GRANT SELECT, INSERT ON reporting.daily_report_revisions TO ${appRole};
