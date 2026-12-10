package rw.ragis.guest.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/**
 * A short-lived session opened by scanning a facility's QR code. The guest's device holds a random
 * secret; only its SHA-256 is stored. One session allows one submission.
 */
@Entity
@Table(schema = "identity", name = "registration_sessions")
public class RegistrationSession extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "link_id")
    private UUID linkId;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "secret_hash")
    private String secretHash;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "expires_at")
    private Instant expiresAt;
    @Column(name = "submitted_at")
    private Instant submittedAt;

    protected RegistrationSession() {
    }

    public RegistrationSession(UUID linkId, UUID facilityId, String secretHash, Instant expiresAt) {
        this.id = Ids.newId();
        this.linkId = linkId;
        this.facilityId = facilityId;
        this.secretHash = secretHash;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }

    public void markSubmitted() {
        this.submittedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getLinkId() {
        return linkId;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public String getSecretHash() {
        return secretHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }
}
