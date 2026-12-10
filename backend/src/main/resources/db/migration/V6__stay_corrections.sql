-- Corrections of stay times by the facility manager (assumption A-13). The stay row holds the
-- corrected times; every correction is kept here with the previous values and the reason, and
-- cannot be changed or removed afterwards.

CREATE TABLE hotel_ops.stay_corrections
(
    id                      uuid PRIMARY KEY,
    stay_id                 uuid         NOT NULL REFERENCES hotel_ops.stays (id),
    previous_checked_in_at  timestamptz  NOT NULL,
    previous_checked_out_at timestamptz,
    checked_in_at           timestamptz  NOT NULL,
    checked_out_at          timestamptz,
    reason                  varchar(500) NOT NULL CHECK (length(btrim(reason)) >= 5),
    corrected_by            varchar(64)  NOT NULL,
    corrected_at            timestamptz  NOT NULL,
    CHECK (checked_out_at IS NULL OR checked_out_at > checked_in_at)
);
CREATE INDEX stay_corrections_stay_idx ON hotel_ops.stay_corrections (stay_id, corrected_at);

CREATE TRIGGER stay_corrections_append_only
    BEFORE UPDATE OR DELETE ON hotel_ops.stay_corrections
    FOR EACH ROW EXECUTE FUNCTION audit.reject_modification();

-- Room categories can now be renamed and deactivated; keep who changed them last.
ALTER TABLE hotel_ops.room_categories
    ADD COLUMN updated_at timestamptz,
    ADD COLUMN updated_by varchar(64);

GRANT SELECT, INSERT ON hotel_ops.stay_corrections TO ${appRole};
