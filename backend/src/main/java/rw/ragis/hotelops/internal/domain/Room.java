package rw.ragis.hotelops.internal.domain;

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

@Entity
@Table(schema = "hotel_ops", name = "rooms")
public class Room {

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "category_id")
    private UUID categoryId;
    @Column(name = "room_number")
    private String roomNumber;
    private String floor;
    @Column(name = "max_occupancy")
    private int maxOccupancy;
    @Enumerated(EnumType.STRING)
    private RoomStatus status;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "updated_at")
    private Instant updatedAt;
    @Column(name = "updated_by")
    private String updatedBy;

    protected Room() {
    }

    public Room(UUID facilityId, UUID categoryId, String roomNumber, String floor, int maxOccupancy, String actor) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.categoryId = categoryId;
        this.roomNumber = roomNumber;
        this.floor = floor;
        this.maxOccupancy = maxOccupancy;
        this.status = RoomStatus.AVAILABLE;
        this.createdAt = Instant.now();
        this.createdBy = actor;
        this.updatedAt = createdAt;
        this.updatedBy = actor;
    }

    public void changeStatus(RoomStatus target, String actor) {
        this.status = target;
        this.updatedAt = Instant.now();
        this.updatedBy = actor;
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

    public UUID getCategoryId() {
        return categoryId;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public String getFloor() {
        return floor;
    }

    public int getMaxOccupancy() {
        return maxOccupancy;
    }

    public RoomStatus getStatus() {
        return status;
    }
}
