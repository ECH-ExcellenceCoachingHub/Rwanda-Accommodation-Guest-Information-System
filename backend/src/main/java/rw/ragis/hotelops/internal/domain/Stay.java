package rw.ragis.hotelops.internal.domain;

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

/** One guest's stay at a facility. Never deleted; errors are voided with a reason. */
@Entity
@Table(schema = "hotel_ops", name = "stays")
public class Stay {

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "guest_id")
    private UUID guestId;
    @Enumerated(EnumType.STRING)
    private StayStatus status;
    @Enumerated(EnumType.STRING)
    private StayPurpose purpose;
    @Column(name = "checked_in_at")
    private Instant checkedInAt;
    @Column(name = "check_in_recorded_at")
    private Instant checkInRecordedAt;
    @Column(name = "late_entry")
    private boolean lateEntry;
    @Column(name = "expected_check_out_date")
    private LocalDate expectedCheckOutDate;
    @Column(name = "checked_out_at")
    private Instant checkedOutAt;
    @Column(name = "check_out_recorded_at")
    private Instant checkOutRecordedAt;
    @Column(name = "checked_in_by")
    private String checkedInBy;
    @Column(name = "checked_out_by")
    private String checkedOutBy;
    @Column(name = "void_reason")
    private String voidReason;
    @Column(name = "voided_by")
    private String voidedBy;
    @Column(name = "voided_at")
    private Instant voidedAt;

    protected Stay() {
    }

    public Stay(UUID facilityId, UUID guestId, StayPurpose purpose, Instant checkedInAt, boolean lateEntry,
                LocalDate expectedCheckOutDate, String actor) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.guestId = guestId;
        this.status = StayStatus.IN_HOUSE;
        this.purpose = purpose;
        this.checkedInAt = checkedInAt;
        this.checkInRecordedAt = Instant.now();
        this.lateEntry = lateEntry;
        this.expectedCheckOutDate = expectedCheckOutDate;
        this.checkedInBy = actor;
    }

    public void checkOut(Instant at, String actor) {
        this.status = StayStatus.CHECKED_OUT;
        this.checkedOutAt = at;
        this.checkOutRecordedAt = Instant.now();
        this.checkedOutBy = actor;
    }

    public void voidStay(String reason, String actor) {
        this.status = StayStatus.VOIDED;
        this.voidReason = reason;
        this.voidedBy = actor;
        this.voidedAt = Instant.now();
    }

    /** Manager correction of recorded times; the previous values are kept in {@link StayCorrection}. */
    public void correctTimes(Instant checkedInAt, Instant checkedOutAt, boolean lateEntry) {
        this.checkedInAt = checkedInAt;
        this.checkedOutAt = checkedOutAt;
        this.lateEntry = lateEntry;
    }

    public void extend(LocalDate expectedCheckOutDate) {
        this.expectedCheckOutDate = expectedCheckOutDate;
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

    public UUID getGuestId() {
        return guestId;
    }

    public StayStatus getStatus() {
        return status;
    }

    public StayPurpose getPurpose() {
        return purpose;
    }

    public Instant getCheckedInAt() {
        return checkedInAt;
    }

    public Instant getCheckInRecordedAt() {
        return checkInRecordedAt;
    }

    public boolean isLateEntry() {
        return lateEntry;
    }

    public LocalDate getExpectedCheckOutDate() {
        return expectedCheckOutDate;
    }

    public Instant getCheckedOutAt() {
        return checkedOutAt;
    }

    public String getVoidReason() {
        return voidReason;
    }

    public Instant getVoidedAt() {
        return voidedAt;
    }
}
