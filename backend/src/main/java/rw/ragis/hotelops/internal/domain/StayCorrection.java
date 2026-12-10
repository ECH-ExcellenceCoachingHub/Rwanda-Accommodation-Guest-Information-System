package rw.ragis.hotelops.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** A manager's correction of a stay's times: previous and new values with the reason (append-only). */
@Entity
@Table(schema = "hotel_ops", name = "stay_corrections")
public class StayCorrection extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "stay_id")
    private UUID stayId;
    @Column(name = "previous_checked_in_at")
    private Instant previousCheckedInAt;
    @Column(name = "previous_checked_out_at")
    private Instant previousCheckedOutAt;
    @Column(name = "checked_in_at")
    private Instant checkedInAt;
    @Column(name = "checked_out_at")
    private Instant checkedOutAt;
    private String reason;
    @Column(name = "corrected_by")
    private String correctedBy;
    @Column(name = "corrected_at")
    private Instant correctedAt;

    protected StayCorrection() {
    }

    public StayCorrection(UUID stayId, Instant previousCheckedInAt, Instant previousCheckedOutAt, Instant checkedInAt,
                          Instant checkedOutAt, String reason, String actor) {
        this.id = Ids.newId();
        this.stayId = stayId;
        this.previousCheckedInAt = previousCheckedInAt;
        this.previousCheckedOutAt = previousCheckedOutAt;
        this.checkedInAt = checkedInAt;
        this.checkedOutAt = checkedOutAt;
        this.reason = reason;
        this.correctedBy = actor;
        this.correctedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    public Instant getPreviousCheckedInAt() {
        return previousCheckedInAt;
    }

    public Instant getPreviousCheckedOutAt() {
        return previousCheckedOutAt;
    }

    public Instant getCheckedInAt() {
        return checkedInAt;
    }

    public Instant getCheckedOutAt() {
        return checkedOutAt;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCorrectedAt() {
        return correctedAt;
    }
}
