package rw.ragis.guest.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** A facility has registered this guest; the basis of hotel staff access to the guest record. */
@Entity
@Table(schema = "identity", name = "facility_guests")
public class FacilityGuest extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "guest_id")
    private UUID guestId;
    @Column(name = "first_linked_at")
    private Instant firstLinkedAt;
    @Column(name = "first_linked_by")
    private String firstLinkedBy;
    @Column(name = "last_linked_at")
    private Instant lastLinkedAt;

    protected FacilityGuest() {
    }

    public FacilityGuest(UUID facilityId, UUID guestId, String actor) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.guestId = guestId;
        this.firstLinkedAt = Instant.now();
        this.firstLinkedBy = actor;
        this.lastLinkedAt = firstLinkedAt;
    }

    public void touch() {
        this.lastLinkedAt = Instant.now();
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public UUID getGuestId() {
        return guestId;
    }

    public Instant getFirstLinkedAt() {
        return firstLinkedAt;
    }

    public Instant getLastLinkedAt() {
        return lastLinkedAt;
    }

    @Override
    public UUID getId() {
        return id;
    }
}
