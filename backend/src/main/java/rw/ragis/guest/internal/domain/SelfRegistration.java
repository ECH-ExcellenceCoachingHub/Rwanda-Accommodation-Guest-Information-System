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
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.shared.Ids;

/**
 * Details a guest submitted through the facility's QR link, waiting for reception to check them
 * against the physical document. The details are one encrypted payload; it is cleared when the
 * submission is accepted (the guest record then holds the data), rejected or expired.
 */
@Entity
@Table(schema = "identity", name = "self_registrations")
public class SelfRegistration {

    public enum Status { PENDING, ACCEPTED, REJECTED, EXPIRED }

    @Id
    private UUID id;
    @Version
    private Long version;
    private String reference;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "link_id")
    private UUID linkId;
    @Column(name = "session_id")
    private UUID sessionId;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(name = "payload_enc")
    private String payloadEnc;
    @Enumerated(EnumType.STRING)
    @Column(name = "document_type")
    private IdentityDocumentType documentType;
    @Column(name = "consent_version")
    private String consentVersion;
    @Column(name = "submitted_at")
    private Instant submittedAt;
    @Column(name = "expires_at")
    private Instant expiresAt;
    @Column(name = "status_secret_hash")
    private String statusSecretHash;
    @Column(name = "guest_id")
    private UUID guestId;
    @Column(name = "decided_at")
    private Instant decidedAt;
    @Column(name = "decided_by")
    private String decidedBy;
    @Column(name = "decision_reason")
    private String decisionReason;
    @Column(name = "personal_data_cleared_at")
    private Instant personalDataClearedAt;

    protected SelfRegistration() {
    }

    public SelfRegistration(UUID id, String reference, UUID facilityId, UUID linkId, UUID sessionId,
                            IdentityDocumentType documentType, String payloadEnc, String consentVersion,
                            Instant expiresAt, String statusSecretHash) {
        this.id = id;
        this.reference = reference;
        this.facilityId = facilityId;
        this.linkId = linkId;
        this.sessionId = sessionId;
        this.status = Status.PENDING;
        this.documentType = documentType;
        this.payloadEnc = payloadEnc;
        this.consentVersion = consentVersion;
        this.submittedAt = Instant.now();
        this.expiresAt = expiresAt;
        this.statusSecretHash = statusSecretHash;
    }

    public static UUID newId() {
        return Ids.newId();
    }

    public void accept(UUID guestId, String actor) {
        close(Status.ACCEPTED, actor, null);
        this.guestId = guestId;
    }

    public void reject(String reason, String actor) {
        close(Status.REJECTED, actor, reason);
    }

    public void expire() {
        close(Status.EXPIRED, "system", "Not processed before it expired");
    }

    private void close(Status to, String actor, String reason) {
        this.status = to;
        this.decidedAt = Instant.now();
        this.decidedBy = actor;
        this.decisionReason = reason;
        this.payloadEnc = null;
        this.personalDataClearedAt = decidedAt;
    }

    public boolean isPending() {
        return status == Status.PENDING;
    }

    public boolean isExpired(Instant now) {
        return status == Status.PENDING && expiresAt.isBefore(now);
    }

    public UUID getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getReference() {
        return reference;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public Status getStatus() {
        return status;
    }

    public String getPayloadEnc() {
        return payloadEnc;
    }

    public IdentityDocumentType getDocumentType() {
        return documentType;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public String getStatusSecretHash() {
        return statusSecretHash;
    }

    public UUID getGuestId() {
        return guestId;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionReason() {
        return decisionReason;
    }
}
