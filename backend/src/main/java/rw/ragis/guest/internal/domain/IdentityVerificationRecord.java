package rw.ragis.guest.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import rw.ragis.integration.IdentityVerificationResult;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** One verification attempt (append-only). */
@Entity
@Immutable
@Table(schema = "identity", name = "identity_verifications")
public class IdentityVerificationRecord extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "guest_id")
    private UUID guestId;
    @Column(name = "facility_id")
    private UUID facilityId;
    private String provider;
    @Enumerated(EnumType.STRING)
    private IdentityVerificationResult.Outcome outcome;
    private String source;
    @Column(name = "requested_by")
    private String requestedBy;
    @Column(name = "requested_at")
    private Instant requestedAt;

    protected IdentityVerificationRecord() {
    }

    public IdentityVerificationRecord(UUID guestId, UUID facilityId, IdentityVerificationResult result, String actor) {
        this.id = Ids.newId();
        this.guestId = guestId;
        this.facilityId = facilityId;
        this.provider = result.provider();
        this.outcome = result.outcome();
        this.source = result.source();
        this.requestedBy = actor;
        this.requestedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    public String getProvider() {
        return provider;
    }

    public IdentityVerificationResult.Outcome getOutcome() {
        return outcome;
    }

    public String getSource() {
        return source;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }
}
