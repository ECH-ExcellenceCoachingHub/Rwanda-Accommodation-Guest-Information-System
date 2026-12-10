package rw.ragis.reporting;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Submitted daily report figures (current revision) for analysis modules. Hotel-reported counts
 * only; callers must already have authorized the user for these facilities.
 */
public interface ReportedFigures {

    List<FacilityDay> submitted(Collection<UUID> facilityIds, LocalDate from, LocalDate to);

    record FacilityDay(UUID facilityId, LocalDate date, int revision, boolean late, int checkIns, int activeStays,
                       int occupiedRooms, int availableRooms, int roomNights) {
    }
}
