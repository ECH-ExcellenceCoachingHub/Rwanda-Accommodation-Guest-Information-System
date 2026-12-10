package rw.ragis.hotelops.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;

@Entity
@Table(schema = "hotel_ops", name = "room_categories")
public class RoomCategory {

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_id")
    private UUID facilityId;
    private String name;
    private String description;
    @Column(name = "max_occupancy")
    private int maxOccupancy;
    private boolean active;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "updated_at")
    private Instant updatedAt;
    @Column(name = "updated_by")
    private String updatedBy;

    protected RoomCategory() {
    }

    public RoomCategory(UUID facilityId, String name, String description, int maxOccupancy, String actor) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.name = name;
        this.description = description;
        this.maxOccupancy = maxOccupancy;
        this.active = true;
        this.createdAt = Instant.now();
        this.createdBy = actor;
    }

    public void update(String name, String description, int maxOccupancy, boolean active, String actor) {
        this.name = name;
        this.description = description;
        this.maxOccupancy = maxOccupancy;
        this.active = active;
        this.updatedAt = Instant.now();
        this.updatedBy = actor;
    }

    public Long getVersion() {
        return version;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public int getMaxOccupancy() {
        return maxOccupancy;
    }

    public boolean isActive() {
        return active;
    }
}
