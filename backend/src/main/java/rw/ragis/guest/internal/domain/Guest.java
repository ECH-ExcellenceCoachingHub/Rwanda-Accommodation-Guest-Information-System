package rw.ragis.guest.internal.domain;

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
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.integration.IdentityVerificationResult;

/**
 * A guest identity, keyed by identity document. Encrypted columns hold ciphertext produced by the
 * application service; this entity never sees the keys. {@link #toString()} is deliberately not
 * overridden with field values.
 */
@Entity
@Table(schema = "identity", name = "guests")
public class Guest {

    @Id
    private UUID id;
    @Version
    private Long version;
    @Enumerated(EnumType.STRING)
    @Column(name = "document_type")
    private IdentityDocumentType documentType;
    @Column(name = "issuing_country")
    private String issuingCountry;
    @Column(name = "document_number_enc")
    private String documentNumberEncrypted;
    @Column(name = "document_number_last4")
    private String documentNumberLast4;
    @Column(name = "document_blind_index")
    private String documentBlindIndex;
    @Column(name = "given_names")
    private String givenNames;
    private String surname;
    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;
    @Enumerated(EnumType.STRING)
    private Sex sex;
    private String nationality;
    @Column(name = "phone_enc")
    private String phoneEncrypted;
    @Column(name = "email_enc")
    private String emailEncrypted;
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status")
    private VerificationStatus verificationStatus;
    @Column(name = "verification_source")
    private String verificationSource;
    @Column(name = "verified_at")
    private Instant verifiedAt;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "updated_at")
    private Instant updatedAt;
    @Column(name = "updated_by")
    private String updatedBy;

    protected Guest() {
    }

    public Guest(UUID id, IdentityDocumentType documentType, String issuingCountry, String documentNumberEncrypted,
                 String documentNumberLast4, String documentBlindIndex, String actor) {
        this.id = id;
        this.documentType = documentType;
        this.issuingCountry = issuingCountry;
        this.documentNumberEncrypted = documentNumberEncrypted;
        this.documentNumberLast4 = documentNumberLast4;
        this.documentBlindIndex = documentBlindIndex;
        this.verificationStatus = VerificationStatus.UNVERIFIED;
        this.createdAt = Instant.now();
        this.createdBy = actor;
        this.updatedAt = createdAt;
        this.updatedBy = actor;
    }

    /** Personal details; a verified record is immutable (it matches the authoritative record). */
    public void setPersonalDetails(String givenNames, String surname, LocalDate dateOfBirth, Sex sex,
                                   String nationality, String actor) {
        if (verificationStatus == VerificationStatus.VERIFIED) {
            throw new IllegalStateException("Verified identity details cannot be changed");
        }
        this.givenNames = givenNames;
        this.surname = surname;
        this.dateOfBirth = dateOfBirth;
        this.sex = sex;
        this.nationality = nationality;
        touch(actor);
    }

    public void setContact(String phoneEncrypted, String emailEncrypted, String actor) {
        this.phoneEncrypted = phoneEncrypted;
        this.emailEncrypted = emailEncrypted;
        touch(actor);
    }

    public void reencryptDocumentNumber(String documentNumberEncrypted) {
        this.documentNumberEncrypted = documentNumberEncrypted;
    }

    /**
     * Applies a verification outcome. UNAVAILABLE and NOT_SUPPORTED leave the record unverified but
     * do not erase an earlier definite outcome (MISMATCH, NOT_FOUND).
     */
    public void applyVerification(IdentityVerificationResult result, String actor) {
        switch (result.outcome()) {
            case VERIFIED -> {
                verificationStatus = VerificationStatus.VERIFIED;
                verifiedAt = Instant.now();
                verificationSource = result.source();
            }
            case MISMATCH -> {
                verificationStatus = VerificationStatus.MISMATCH;
                verificationSource = result.source();
            }
            case NOT_FOUND -> {
                verificationStatus = VerificationStatus.NOT_FOUND;
                verificationSource = result.source();
            }
            case UNAVAILABLE, NOT_SUPPORTED -> {
                if (verificationSource == null) {
                    verificationSource = result.source();
                }
            }
        }
        touch(actor);
    }

    private void touch(String actor) {
        this.updatedAt = Instant.now();
        this.updatedBy = actor;
    }

    public UUID getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public IdentityDocumentType getDocumentType() {
        return documentType;
    }

    public String getIssuingCountry() {
        return issuingCountry;
    }

    public String getDocumentNumberEncrypted() {
        return documentNumberEncrypted;
    }

    public String getDocumentNumberLast4() {
        return documentNumberLast4;
    }

    public String getGivenNames() {
        return givenNames;
    }

    public String getSurname() {
        return surname;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public Sex getSex() {
        return sex;
    }

    public String getNationality() {
        return nationality;
    }

    public String getPhoneEncrypted() {
        return phoneEncrypted;
    }

    public String getEmailEncrypted() {
        return emailEncrypted;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getVerificationSource() {
        return verificationSource;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
