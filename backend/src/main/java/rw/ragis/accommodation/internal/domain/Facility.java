package rw.ragis.accommodation.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.error.BusinessRuleException;

/**
 * One accommodation premises with its own RAGIS Facility ID. The PostGIS {@code location} column is
 * generated in the database from latitude/longitude and is used only by spatial queries.
 */
@Entity
@Table(schema = "accommodation", name = "accommodation_facilities")
public class Facility {

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_code")
    private String facilityCode;
    @Column(name = "business_id")
    private UUID businessId;
    @Column(name = "category_code")
    private String categoryCode;
    private String name;
    @Column(name = "district_code")
    private String districtCode;
    private String sector;
    private String cell;
    @Column(name = "street_address")
    private String streetAddress;
    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;
    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;
    @Column(name = "declared_room_count")
    private int declaredRoomCount;
    @Column(name = "declared_bed_capacity")
    private int declaredBedCapacity;
    @Column(name = "manager_name")
    private String managerName;
    @Column(name = "manager_phone")
    private String managerPhone;
    @Column(name = "manager_email")
    private String managerEmail;
    @Enumerated(EnumType.STRING)
    private FacilityStatus status;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "updated_at")
    private Instant updatedAt;
    @Column(name = "updated_by")
    private String updatedBy;

    protected Facility() {
    }

    public Facility(String facilityCode, UUID businessId, FacilityProfile profile, String actor) {
        Instant now = Instant.now();
        this.id = Ids.newId();
        this.facilityCode = facilityCode;
        this.businessId = businessId;
        this.status = FacilityStatus.PENDING_VERIFICATION;
        this.createdAt = now;
        this.createdBy = actor;
        apply(profile, actor, now);
    }

    /** Profile fields editable by the facility manager. */
    public record FacilityProfile(String name, String categoryCode, String districtCode, String sector, String cell,
                                  String streetAddress, BigDecimal latitude, BigDecimal longitude,
                                  int declaredRoomCount, int declaredBedCapacity, String managerName,
                                  String managerPhone, String managerEmail) {
    }

    public void updateProfile(FacilityProfile profile, String actor) {
        if (status == FacilityStatus.CLOSED) {
            throw new BusinessRuleException("facility.closed", "A closed facility cannot be modified.");
        }
        apply(profile, actor, Instant.now());
    }

    /** Applies a lifecycle transition; the caller records history and authorises the actor. */
    public FacilityStatus transitionTo(FacilityStatus target, String actor) {
        if (!status.canTransitionTo(target)) {
            throw new BusinessRuleException("facility.invalid-transition",
                    "A facility in status " + status + " cannot move to " + target + ".");
        }
        FacilityStatus previous = status;
        status = target;
        touch(actor, Instant.now());
        return previous;
    }

    private void apply(FacilityProfile p, String actor, Instant now) {
        this.name = p.name();
        this.categoryCode = p.categoryCode();
        this.districtCode = p.districtCode();
        this.sector = p.sector();
        this.cell = p.cell();
        this.streetAddress = p.streetAddress();
        this.latitude = p.latitude();
        this.longitude = p.longitude();
        this.declaredRoomCount = p.declaredRoomCount();
        this.declaredBedCapacity = p.declaredBedCapacity();
        this.managerName = p.managerName();
        this.managerPhone = p.managerPhone();
        this.managerEmail = p.managerEmail();
        touch(actor, now);
    }

    private void touch(String actor, Instant now) {
        this.updatedAt = now;
        this.updatedBy = actor;
    }

    public UUID getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getFacilityCode() {
        return facilityCode;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public String getCategoryCode() {
        return categoryCode;
    }

    public String getName() {
        return name;
    }

    public String getDistrictCode() {
        return districtCode;
    }

    public String getSector() {
        return sector;
    }

    public String getCell() {
        return cell;
    }

    public String getStreetAddress() {
        return streetAddress;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public int getDeclaredRoomCount() {
        return declaredRoomCount;
    }

    public int getDeclaredBedCapacity() {
        return declaredBedCapacity;
    }

    public String getManagerName() {
        return managerName;
    }

    public String getManagerPhone() {
        return managerPhone;
    }

    public String getManagerEmail() {
        return managerEmail;
    }

    public FacilityStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
