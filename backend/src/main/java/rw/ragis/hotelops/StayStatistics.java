package rw.ragis.hotelops;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Daily operational figures of a facility, derived from the individual stay records (which remain
 * the source of truth). Days are Rwanda (Africa/Kigali) calendar days. Contains counts and guest
 * ids only; callers must already have authorized the user for the facility.
 */
public interface StayStatistics {

    DailyFigures daily(UUID facilityId, LocalDate date);

    /**
     * Room-nights derived from stay records per facility over [from, to] (inclusive Rwanda dates),
     * using the same daily rule as {@link DailyFigures#roomNights()}; facilities without any are omitted.
     */
    java.util.Map<UUID, Long> roomNights(java.util.Collection<UUID> facilityIds, LocalDate from, LocalDate to);

    /**
     * @param checkIns        non-voided stays that started on the day
     * @param checkOuts       stays checked out on the day
     * @param activeStays     stays in house at the end of the day
     * @param occupiedRooms   distinct rooms occupied at the end of the day
     * @param roomsInService  rooms currently AVAILABLE (room status history is not kept)
     * @param roomNights      rooms occupied overnight into the next day, plus rooms used only by
     *                        day-use stays that started and ended on the day (assumption A-18)
     * @param cancelledStays  stays voided on the day
     * @param corrections     stay time corrections recorded on the day
     * @param inHouseGuestIds guests in house at the end of the day
     */
    record DailyFigures(long checkIns, long checkOuts, long activeStays, long occupiedRooms, long roomsInService,
                        long roomNights, long cancelledStays, long corrections, List<UUID> inHouseGuestIds) {
    }
}
