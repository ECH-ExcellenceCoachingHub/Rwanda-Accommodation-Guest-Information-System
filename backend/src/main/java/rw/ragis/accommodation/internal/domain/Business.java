package rw.ragis.accommodation.internal.domain;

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

/** A taxpayer (legal person or sole proprietor) that operates one or more accommodation facilities. */
@Entity
@Table(schema = "accommodation", name = "businesses")
public class Business {

    @Id
    private UUID id;
    @Version
    private Long version;
    private String tin;
    @Column(name = "legal_name")
    private String legalName;
    @Column(name = "trading_name")
    private String tradingName;
    @Enumerated(EnumType.STRING)
    @Column(name = "tin_verification_status")
    private TinVerificationStatus tinVerificationStatus;
    @Column(name = "registry_source")
    private String registrySource;
    @Column(name = "registry_taxpayer_status")
    private String registryTaxpayerStatus;
    @Column(name = "registry_checked_at")
    private Instant registryCheckedAt;
    @Column(name = "contact_email")
    private String contactEmail;
    @Column(name = "contact_phone")
    private String contactPhone;
    @Column(name = "postal_address")
    private String postalAddress;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "updated_at")
    private Instant updatedAt;
    @Column(name = "updated_by")
    private String updatedBy;

    protected Business() {
    }

    public Business(String tin, String legalName, String tradingName, TinVerificationStatus tinStatus,
                    String registrySource, String registryTaxpayerStatus, String contactEmail, String contactPhone,
                    String postalAddress, String actor) {
        Instant now = Instant.now();
        this.id = Ids.newId();
        this.tin = tin;
        this.legalName = legalName;
        this.tradingName = tradingName;
        this.tinVerificationStatus = tinStatus;
        this.registrySource = registrySource;
        this.registryTaxpayerStatus = registryTaxpayerStatus;
        this.registryCheckedAt = now;
        this.contactEmail = contactEmail;
        this.contactPhone = contactPhone;
        this.postalAddress = postalAddress;
        this.createdAt = now;
        this.createdBy = actor;
        this.updatedAt = now;
        this.updatedBy = actor;
    }

    public UUID getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getTin() {
        return tin;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getTradingName() {
        return tradingName;
    }

    public TinVerificationStatus getTinVerificationStatus() {
        return tinVerificationStatus;
    }

    public String getRegistrySource() {
        return registrySource;
    }

    public String getRegistryTaxpayerStatus() {
        return registryTaxpayerStatus;
    }

    public Instant getRegistryCheckedAt() {
        return registryCheckedAt;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public String getPostalAddress() {
        return postalAddress;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
