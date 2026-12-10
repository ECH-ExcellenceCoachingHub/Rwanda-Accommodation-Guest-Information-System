package rw.ragis.hotelops;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Individual (non-voided) stay records overlapping a period, for approved institutional
 * information requests. The caller must have authorised the access and logs every delivery.
 */
public interface StayRecords {

    /** Stays of one guest at the given facilities. */
    List<StayRecord> forGuest(UUID guestId, Collection<UUID> facilityIds, Instant from, Instant to);

    /** All stays at one facility. */
    List<StayRecord> forFacility(UUID facilityId, Instant from, Instant to);

    /**
     * @param roomNumbers rooms in the order they were occupied
     * @param roomNights  room-nights on Rwanda calendar dates (so far, if still in house)
     */
    record StayRecord(UUID stayId, UUID facilityId, UUID guestId, String status, String purpose, Instant checkedInAt,
                      Instant checkedOutAt, LocalDate expectedCheckOutDate, List<String> roomNumbers, long roomNights) {
    }
}
