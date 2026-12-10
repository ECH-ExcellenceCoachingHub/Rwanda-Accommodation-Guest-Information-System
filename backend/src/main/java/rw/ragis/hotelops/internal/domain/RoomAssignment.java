package rw.ragis.hotelops.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** The room a stay occupies during a period; room changes close one assignment and open another. */
@Entity
@Table(schema = "hotel_ops", name = "room_assignments")
public class RoomAssignment extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "stay_id")
    private UUID stayId;
    @Column(name = "room_id")
    private UUID roomId;
    @Column(name = "started_at")
    private Instant startedAt;
    @Column(name = "ended_at")
    private Instant endedAt;
    @Column(name = "change_reason")
    private String changeReason;
    @Column(name = "assigned_by")
    private String assignedBy;
    private boolean voided;

    protected RoomAssignment() {
    }

    public RoomAssignment(UUID stayId, UUID roomId, Instant startedAt, String changeReason, String actor) {
        this.id = Ids.newId();
        this.stayId = stayId;
        this.roomId = roomId;
        this.startedAt = startedAt;
        this.changeReason = changeReason;
        this.assignedBy = actor;
    }

    public void end(Instant at) {
        this.endedAt = at;
    }

    public void retime(Instant startedAt, Instant endedAt) {
        this.startedAt = startedAt;
        this.endedAt = endedAt;
    }

    public void voidAssignment() {
        this.voided = true;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getStayId() {
        return stayId;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public boolean isVoided() {
        return voided;
    }
}
