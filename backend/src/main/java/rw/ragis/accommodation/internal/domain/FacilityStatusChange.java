package rw.ragis.accommodation.internal.domain;

import rw.ragis.shared.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import rw.ragis.shared.Ids;

/** Append-only record of a facility lifecycle change (DB trigger rejects updates and deletes). */
@Entity
@Immutable
@Table(schema = "accommodation", name = "facility_status_history")
public class FacilityStatusChange extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status")
    private FacilityStatus fromStatus;
    @Enumerated(EnumType.STRING)
    @Column(name = "to_status")
    private FacilityStatus toStatus;
    private String reason;
    @Column(name = "changed_by")
    private String changedBy;
    @Column(name = "changed_by_institution")
    private String changedByInstitution;
    @Column(name = "changed_at")
    private Instant changedAt;

    protected FacilityStatusChange() {
    }

    public FacilityStatusChange(UUID facilityId, FacilityStatus from, FacilityStatus to, String reason,
                                String actor, String actorInstitution) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.fromStatus = from;
        this.toStatus = to;
        this.reason = reason;
        this.changedBy = actor;
        this.changedByInstitution = actorInstitution;
        this.changedAt = Instant.now();
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public FacilityStatus getFromStatus() {
        return fromStatus;
    }

    public FacilityStatus getToStatus() {
        return toStatus;
    }

    public String getReason() {
        return reason;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public String getChangedByInstitution() {
        return changedByInstitution;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
