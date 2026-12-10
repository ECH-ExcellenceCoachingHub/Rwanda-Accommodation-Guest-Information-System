package rw.ragis.accommodation.internal.domain;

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
import rw.ragis.shared.Ids;
import rw.ragis.shared.error.BusinessRuleException;

/** An operating licence or equivalent verification record submitted for a facility. */
@Entity
@Table(schema = "accommodation", name = "facility_licenses")
public class FacilityLicense {

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "license_type")
    private String licenseType;
    @Column(name = "license_number")
    private String licenseNumber;
    @Column(name = "issuing_authority")
    private String issuingAuthority;
    @Column(name = "issued_on")
    private LocalDate issuedOn;
    @Column(name = "expires_on")
    private LocalDate expiresOn;
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status")
    private LicenseVerificationStatus verificationStatus;
    @Column(name = "verification_note")
    private String verificationNote;
    @Column(name = "verified_by")
    private String verifiedBy;
    @Column(name = "verified_at")
    private Instant verifiedAt;
    @Column(name = "submitted_by")
    private String submittedBy;
    @Column(name = "submitted_at")
    private Instant submittedAt;

    protected FacilityLicense() {
    }

    public FacilityLicense(UUID facilityId, String licenseType, String licenseNumber, String issuingAuthority,
                           LocalDate issuedOn, LocalDate expiresOn, String actor) {
        if (expiresOn != null && expiresOn.isBefore(issuedOn)) {
            throw new BusinessRuleException("license.invalid-dates", "Expiry date cannot be before the issue date.");
        }
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.licenseType = licenseType;
        this.licenseNumber = licenseNumber;
        this.issuingAuthority = issuingAuthority;
        this.issuedOn = issuedOn;
        this.expiresOn = expiresOn;
        this.verificationStatus = LicenseVerificationStatus.PENDING_VERIFICATION;
        this.submittedBy = actor;
        this.submittedAt = Instant.now();
    }

    public void decide(LicenseVerificationStatus decision, String note, String actor) {
        if (decision == LicenseVerificationStatus.PENDING_VERIFICATION) {
            throw new BusinessRuleException("license.invalid-decision", "A decision must be VERIFIED or REJECTED.");
        }
        if (verificationStatus != LicenseVerificationStatus.PENDING_VERIFICATION) {
            throw new BusinessRuleException("license.already-decided",
                    "This licence has already been " + verificationStatus + ".");
        }
        this.verificationStatus = decision;
        this.verificationNote = note;
        this.verifiedBy = actor;
        this.verifiedAt = Instant.now();
    }

    public boolean isValidOn(LocalDate date) {
        return verificationStatus == LicenseVerificationStatus.VERIFIED
                && !issuedOn.isAfter(date)
                && (expiresOn == null || !expiresOn.isBefore(date));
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

    public String getLicenseType() {
        return licenseType;
    }

    public String getLicenseNumber() {
        return licenseNumber;
    }

    public String getIssuingAuthority() {
        return issuingAuthority;
    }

    public LocalDate getIssuedOn() {
        return issuedOn;
    }

    public LocalDate getExpiresOn() {
        return expiresOn;
    }

    public LicenseVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getVerificationNote() {
        return verificationNote;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }
}
