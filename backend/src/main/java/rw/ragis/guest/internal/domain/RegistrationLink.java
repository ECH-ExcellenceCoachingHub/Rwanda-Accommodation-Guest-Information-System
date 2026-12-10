package rw.ragis.guest.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;

/** A facility's QR registration link. The QR carries a signed token naming this link. */
@Entity
@Table(schema = "identity", name = "registration_links")
public class RegistrationLink {

    public enum Status { ACTIVE, REVOKED }

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "revoked_at")
    private Instant revokedAt;
    @Column(name = "revoked_by")
    private String revokedBy;
    @Column(name = "revoke_reason")
    private String revokeReason;

    protected RegistrationLink() {
    }

    public RegistrationLink(UUID facilityId, String actor) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.status = Status.ACTIVE;
        this.createdAt = Instant.now();
        this.createdBy = actor;
    }

    public void revoke(String reason, String actor) {
        this.status = Status.REVOKED;
        this.revokedAt = Instant.now();
        this.revokedBy = actor;
        this.revokeReason = reason;
    }

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getRevokeReason() {
        return revokeReason;
    }
}
