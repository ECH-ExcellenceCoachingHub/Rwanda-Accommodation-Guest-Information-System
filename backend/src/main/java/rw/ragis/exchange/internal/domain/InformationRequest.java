package rw.ragis.exchange.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** An institutional information request and its current state. */
@Entity
@Table(schema = "institutional", name = "information_requests")
public class InformationRequest {

    public enum Status { SUBMITTED, APPROVED, REJECTED, WITHDRAWN }

    @Id
    private UUID id;
    @Version
    private Long version;
    private String reference;
    @Enumerated(EnumType.STRING)
    private RequestCategory category;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(name = "requester_subject")
    private String requesterSubject;
    @Column(name = "requester_username")
    private String requesterUsername;
    @Column(name = "requester_institution")
    private String requesterInstitution;
    @Column(name = "requester_province")
    private String requesterProvince;
    @Column(name = "requester_district")
    private String requesterDistrict;
    private String purpose;
    @Column(name = "legal_basis")
    private String legalBasis;
    @Column(name = "subject_document_type")
    private String subjectDocumentType;
    @Column(name = "subject_issuing_country")
    private String subjectIssuingCountry;
    @Column(name = "subject_document_enc")
    private String subjectDocumentEnc;
    @Column(name = "subject_document_last4")
    private String subjectDocumentLast4;
    @Column(name = "subject_document_index")
    private String subjectDocumentIndex;
    @Column(name = "subject_facility_id")
    private UUID subjectFacilityId;
    @Column(name = "period_from")
    private LocalDate periodFrom;
    @Column(name = "period_to")
    private LocalDate periodTo;
    @Column(name = "submitted_at")
    private Instant submittedAt;
    @Column(name = "review_deadline")
    private Instant reviewDeadline;
    @Column(name = "decided_at")
    private Instant decidedAt;
    @Column(name = "decided_by")
    private String decidedBy;
    @Column(name = "valid_until")
    private Instant validUntil;
    @Column(name = "approved_scope")
    private String approvedScope;

    protected InformationRequest() {
    }

    public InformationRequest(UUID id, String reference, RequestCategory category, String requesterSubject,
                              String requesterUsername, String requesterInstitution, String requesterProvince,
                              String requesterDistrict, String purpose, String legalBasis, LocalDate periodFrom,
                              LocalDate periodTo, Instant reviewDeadline) {
        this.id = id;
        this.reference = reference;
        this.category = category;
        this.status = Status.SUBMITTED;
        this.requesterSubject = requesterSubject;
        this.requesterUsername = requesterUsername;
        this.requesterInstitution = requesterInstitution;
        this.requesterProvince = requesterProvince;
        this.requesterDistrict = requesterDistrict;
        this.purpose = purpose;
        this.legalBasis = legalBasis;
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
        this.submittedAt = Instant.now();
        this.reviewDeadline = reviewDeadline;
    }

    public void subjectDocument(String type, String country, String encrypted, String last4, String index) {
        this.subjectDocumentType = type;
        this.subjectIssuingCountry = country;
        this.subjectDocumentEnc = encrypted;
        this.subjectDocumentLast4 = last4;
        this.subjectDocumentIndex = index;
    }

    public void subjectFacility(UUID facilityId) {
        this.subjectFacilityId = facilityId;
    }

    public void approve(String reviewer, Instant validUntil, String scope) {
        this.status = Status.APPROVED;
        this.decidedAt = Instant.now();
        this.decidedBy = reviewer;
        this.validUntil = validUntil;
        this.approvedScope = scope;
    }

    public void reject(String reviewer) {
        this.status = Status.REJECTED;
        this.decidedAt = Instant.now();
        this.decidedBy = reviewer;
    }

    public void withdraw() {
        this.status = Status.WITHDRAWN;
        this.decidedAt = Instant.now();
    }

    /** Status as shown: SUBMITTED past its review deadline and APPROVED past its validity read EXPIRED. */
    public String effectiveStatus(Instant now) {
        if (status == Status.SUBMITTED && reviewDeadline.isBefore(now)) {
            return "EXPIRED";
        }
        if (status == Status.APPROVED && validUntil.isBefore(now)) {
            return "EXPIRED";
        }
        return status.name();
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

    public RequestCategory getCategory() {
        return category;
    }

    public Status getStatus() {
        return status;
    }

    public String getRequesterSubject() {
        return requesterSubject;
    }

    public String getRequesterUsername() {
        return requesterUsername;
    }

    public String getRequesterInstitution() {
        return requesterInstitution;
    }

    public String getRequesterProvince() {
        return requesterProvince;
    }

    public String getRequesterDistrict() {
        return requesterDistrict;
    }

    public String getPurpose() {
        return purpose;
    }

    public String getLegalBasis() {
        return legalBasis;
    }

    public String getSubjectDocumentType() {
        return subjectDocumentType;
    }

    public String getSubjectIssuingCountry() {
        return subjectIssuingCountry;
    }

    public String getSubjectDocumentEnc() {
        return subjectDocumentEnc;
    }

    public String getSubjectDocumentLast4() {
        return subjectDocumentLast4;
    }

    public UUID getSubjectFacilityId() {
        return subjectFacilityId;
    }

    public LocalDate getPeriodFrom() {
        return periodFrom;
    }

    public LocalDate getPeriodTo() {
        return periodTo;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getReviewDeadline() {
        return reviewDeadline;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public String getApprovedScope() {
        return approvedScope;
    }
}
