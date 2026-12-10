package rw.ragis.hotelops.internal.app;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.guest.GuestDirectory;
import rw.ragis.hotelops.internal.app.HotelWorkplace.Actor;
import rw.ragis.hotelops.internal.domain.Room;
import rw.ragis.hotelops.internal.domain.RoomAssignment;
import rw.ragis.hotelops.internal.domain.RoomAssignmentRepository;
import rw.ragis.hotelops.internal.domain.RoomRepository;
import rw.ragis.hotelops.internal.domain.RoomStatus;
import rw.ragis.hotelops.internal.domain.Stay;
import rw.ragis.hotelops.internal.domain.StayCorrection;
import rw.ragis.hotelops.internal.domain.StayCorrectionRepository;
import rw.ragis.hotelops.internal.domain.StayPurpose;
import rw.ragis.hotelops.internal.domain.StayRepository;
import rw.ragis.hotelops.internal.domain.StayStatus;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.NotFoundException;

/**
 * Stays: check-in, room changes, check-out and voiding of erroneous check-ins.
 *
 * <ul>
 *   <li>Only staff working at an ACTIVE facility check guests in, and only guests registered there.</li>
 *   <li>A room takes guests only while AVAILABLE and below its maximum occupancy; the room row is
 *       locked so concurrent check-ins cannot overfill it.</li>
 *   <li>Times default to now. Late recording is allowed within {@code maxBackdateHours} and is
 *       flagged; future times are refused.</li>
 *   <li>The database refuses overlapping stays of the same guest at the facility and overlapping
 *       room assignments of the same stay (exclusion constraints), whatever the application does.</li>
 *   <li>Nothing is deleted: an erroneous check-in is voided by the manager with a reason.</li>
 * </ul>
 */
@Service
public class StayService {

    private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(2);

    public record StayDetails(Stay stay, GuestDirectory.GuestRef guest, Room currentRoom, List<RoomAssignment> rooms) {
    }

    public record StayRow(Stay stay, GuestDirectory.GuestRef guest, Room currentRoom) {
    }

    public record Occupancy(long roomsInService, long roomsOccupied, long guestsInHouse, long overdue) {
    }

    private final StayRepository stays;
    private final RoomRepository rooms;
    private final RoomAssignmentRepository assignments;
    private final GuestDirectory guests;
    private final HotelWorkplace workplace;
    private final HotelOpsProperties properties;
    private final AuditRecorder audit;
    private final EntityManager entityManager;
    private final StayCorrectionRepository corrections;

    StayService(StayRepository stays, RoomRepository rooms, RoomAssignmentRepository assignments,
                GuestDirectory guests, HotelWorkplace workplace, HotelOpsProperties properties, AuditRecorder audit,
                EntityManager entityManager, StayCorrectionRepository corrections) {
        this.corrections = corrections;
        this.entityManager = entityManager;
        this.stays = stays;
        this.rooms = rooms;
        this.assignments = assignments;
        this.guests = guests;
        this.workplace = workplace;
        this.properties = properties;
        this.audit = audit;
    }

    // ---- Commands --------------------------------------------------------------------------------

    @Transactional
    public Stay checkIn(UUID facilityId, UUID guestId, UUID roomId, Instant checkedInAt, LocalDate expectedCheckOut,
                        StayPurpose purpose) {
        Actor actor = workplace.operational(facilityId, "STAY_CHECK_IN");
        if (guests.registeredAt(facilityId, guestId).isEmpty()) {
            throw new FieldValidationException("guestId", "Register the guest at this facility first.");
        }
        Instant now = Instant.now();
        Instant at = eventTime(checkedInAt, now, "checkedInAt");
        if (expectedCheckOut.isBefore(RoomNights.localDate(at))) {
            throw new FieldValidationException("expectedCheckOutDate", "The expected check-out date is before check-in.");
        }
        if (stays.existsByFacilityIdAndGuestIdAndStatus(facilityId, guestId, StayStatus.IN_HOUSE)) {
            throw new ConflictException("stay.already-in-house", "This guest is already checked in at this facility.");
        }
        Room room = lockRoomWithSpace(facilityId, roomId);
        Stay stay = new Stay(facilityId, guestId, purpose, at, isLate(at, now), expectedCheckOut, actor.subject());
        try {
            stays.saveAndFlush(stay);
            assignments.saveAndFlush(new RoomAssignment(stay.getId(), room.getId(), at, null, actor.subject()));
        } catch (DataIntegrityViolationException e) {
            throw overlap(e);
        }
        audit.record(AuditEntry.success("STAY_CHECKED_IN", "STAY", stay.getId(), facilityId, Map.of(
                "purpose", purpose.name(), "lateEntry", stay.isLateEntry())));
        return stay;
    }

    @Transactional
    public Stay changeRoom(UUID facilityId, UUID stayId, long expectedVersion, UUID roomId, String reason) {
        Actor actor = workplace.staff(facilityId, "STAY_ROOM_CHANGE");
        Stay stay = inHouse(facilityId, stayId, expectedVersion);
        RoomAssignment current = assignments.findOpen(stayId)
                .orElseThrow(() -> new IllegalStateException("In-house stay without an open room assignment"));
        if (current.getRoomId().equals(roomId)) {
            throw new FieldValidationException("roomId", "The guest is already in this room.");
        }
        Room room = lockRoomWithSpace(facilityId, roomId);
        Instant now = Instant.now();
        current.end(now);
        assignments.saveAndFlush(current);
        try {
            assignments.saveAndFlush(new RoomAssignment(stayId, room.getId(), now, reason.strip(), actor.subject()));
        } catch (DataIntegrityViolationException e) {
            throw overlap(e);
        }
        audit.record(AuditEntry.success("STAY_ROOM_CHANGED", "STAY", stayId, facilityId, Map.of()));
        return touch(stay);
    }

    @Transactional
    public Stay checkOut(UUID facilityId, UUID stayId, long expectedVersion, Instant checkedOutAt) {
        Actor actor = workplace.staff(facilityId, "STAY_CHECK_OUT");
        Stay stay = inHouse(facilityId, stayId, expectedVersion);
        Instant now = Instant.now();
        Instant at = eventTime(checkedOutAt, now, "checkedOutAt");
        RoomAssignment current = assignments.findOpen(stayId)
                .orElseThrow(() -> new IllegalStateException("In-house stay without an open room assignment"));
        if (!at.isAfter(current.getStartedAt())) {
            throw new FieldValidationException("checkedOutAt", "Check-out must be after the guest entered the current room.");
        }
        current.end(at);
        stay.checkOut(at, actor.subject());
        try {
            assignments.saveAndFlush(current);
            stays.saveAndFlush(stay);
        } catch (DataIntegrityViolationException e) {
            throw overlap(e);
        }
        audit.record(AuditEntry.success("STAY_CHECKED_OUT", "STAY", stayId, facilityId, Map.of(
                "roomNights", RoomNights.count(stay.getCheckedInAt(), at, today()), "lateEntry", isLate(at, now))));
        return stay;
    }

    @Transactional
    public Stay extend(UUID facilityId, UUID stayId, long expectedVersion, LocalDate expectedCheckOut) {
        workplace.staff(facilityId, "STAY_EXTEND");
        Stay stay = inHouse(facilityId, stayId, expectedVersion);
        if (expectedCheckOut.isBefore(today())) {
            throw new FieldValidationException("expectedCheckOutDate", "The new date cannot be in the past.");
        }
        stay.extend(expectedCheckOut);
        audit.record(AuditEntry.success("STAY_EXTENDED", "STAY", stayId, facilityId, Map.of()));
        return touch(stay);
    }

    /** Corrects a check-in recorded in error. Manager only; the stay and its history are kept. */
    @Transactional
    public Stay voidStay(UUID facilityId, UUID stayId, long expectedVersion, String reason) {
        Actor actor = workplace.manager(facilityId, "STAY_VOID");
        Stay stay = stays.findByIdAndFacilityId(stayId, facilityId).orElseThrow(() -> new NotFoundException("stay"));
        requireVersion(stay, expectedVersion);
        if (stay.getStatus() == StayStatus.VOIDED) {
            throw new BusinessRuleException("stay.already-voided", "This stay is already voided.");
        }
        Instant now = Instant.now();
        for (RoomAssignment a : assignments.findByStayIdOrderByStartedAt(stayId)) {
            if (a.getEndedAt() == null) {
                a.end(now.isAfter(a.getStartedAt()) ? now : a.getStartedAt().plusSeconds(1));
            }
            a.voidAssignment();
        }
        StayStatus from = stay.getStatus();
        stay.voidStay(reason.strip(), actor.subject());
        audit.record(AuditEntry.success("STAY_VOIDED", "STAY", stayId, facilityId, Map.of("previousStatus", from.name())));
        return stay;
    }

    /**
     * Corrects the recorded check-in (and, after check-out, check-out) time of a stay. Manager only,
     * with a reason; the previous values are kept in an append-only correction record. Old and new
     * times must lie within the late-recording window, so long-closed records (and, later, submitted
     * reports) are not rewritten here. Room changes stay where they were: the new times must still
     * enclose them.
     */
    @Transactional
    public Stay correctTimes(UUID facilityId, UUID stayId, long expectedVersion, Instant checkedInAt,
                             Instant checkedOutAt, String reason) {
        Actor actor = workplace.manager(facilityId, "STAY_TIMES_CORRECT");
        Stay stay = stays.findByIdAndFacilityId(stayId, facilityId).orElseThrow(() -> new NotFoundException("stay"));
        requireVersion(stay, expectedVersion);
        if (stay.getStatus() == StayStatus.VOIDED) {
            throw new BusinessRuleException("stay.voided", "A voided stay cannot be corrected.");
        }
        boolean checkedOut = stay.getStatus() == StayStatus.CHECKED_OUT;
        if (checkedOut && checkedOutAt == null) {
            throw new FieldValidationException("checkedOutAt", "Enter the check-out time.");
        }
        if (!checkedOut && checkedOutAt != null) {
            throw new FieldValidationException("checkedOutAt", "The guest has not checked out; use check-out instead.");
        }
        Instant now = Instant.now();
        Instant windowStart = now.minus(Duration.ofHours(properties.maxBackdateHours()));
        if (stay.getCheckedInAt().isBefore(windowStart)
                || (checkedOut && stay.getCheckedOutAt().isBefore(windowStart))) {
            throw new BusinessRuleException("stay.correction-window-passed", "Stays can be corrected here for "
                    + properties.maxBackdateHours() + " hours. Contact the platform administrator.");
        }
        Instant newIn = requiredEventTime(checkedInAt, now, "checkedInAt");
        Instant newOut = checkedOut ? requiredEventTime(checkedOutAt, now, "checkedOutAt") : null;
        if (newOut != null && !newOut.isAfter(newIn)) {
            throw new FieldValidationException("checkedOutAt", "Check-out must be after check-in.");
        }
        if (newIn.equals(stay.getCheckedInAt()) && Objects.equals(newOut, stay.getCheckedOutAt())) {
            throw new BusinessRuleException("stay.correction-unchanged", "The times are unchanged.");
        }

        List<RoomAssignment> history = assignments.findByStayIdOrderByStartedAt(stayId).stream()
                .filter(a -> !a.isVoided()).toList();
        RoomAssignment first = history.getFirst();
        RoomAssignment last = history.getLast();
        Instant firstEnds = history.size() > 1 ? history.get(1).getStartedAt() : (newOut != null ? newOut : now);
        if (!newIn.isBefore(firstEnds)) {
            throw new FieldValidationException("checkedInAt", history.size() > 1
                    ? "Check-in must be before the first room change."
                    : "Check-in must be before check-out.");
        }
        if (newOut != null && history.size() > 1 && !newOut.isAfter(last.getStartedAt())) {
            throw new FieldValidationException("checkedOutAt", "Check-out must be after the last room change.");
        }

        Instant previousIn = stay.getCheckedInAt();
        Instant previousOut = stay.getCheckedOutAt();
        first.retime(newIn, first == last ? newOut : first.getEndedAt());
        if (first != last) {
            last.retime(last.getStartedAt(), newOut);
        }
        stay.correctTimes(newIn, newOut, isLate(newIn, stay.getCheckInRecordedAt()));
        try {
            assignments.saveAllAndFlush(history);
            stays.saveAndFlush(stay);
        } catch (DataIntegrityViolationException e) {
            throw overlap(e);
        }
        corrections.save(new StayCorrection(stayId, previousIn, previousOut, newIn, newOut, reason.strip(),
                actor.subject()));
        audit.record(AuditEntry.success("STAY_TIMES_CORRECTED", "STAY", stayId, facilityId, Map.of(
                "checkInChanged", !newIn.equals(previousIn),
                "checkOutChanged", !Objects.equals(newOut, previousOut))));
        return touch(stay);
    }

    @Transactional(readOnly = true)
    public List<StayCorrection> corrections(UUID facilityId, UUID stayId) {
        workplace.staff(facilityId, "STAY_VIEW");
        stays.findByIdAndFacilityId(stayId, facilityId).orElseThrow(() -> new NotFoundException("stay"));
        return corrections.findByStayIdOrderByCorrectedAt(stayId);
    }

    // ---- Queries ---------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<StayRow> list(UUID facilityId, StayStatus status, UUID guestId, Pageable pageable) {
        workplace.staff(facilityId, "STAYS_VIEW");
        Page<Stay> page = guestId != null ? stays.findByFacilityIdAndGuestId(facilityId, guestId, pageable)
                : status != null ? stays.findByFacilityIdAndStatus(facilityId, status, pageable)
                : stays.findByFacilityId(facilityId, pageable);
        List<UUID> ids = page.getContent().stream().map(Stay::getId).toList();
        Map<UUID, UUID> roomOfStay = new HashMap<>();
        assignments.findOpen(ids).forEach(a -> roomOfStay.put(a.getStayId(), a.getRoomId()));
        Map<UUID, Room> roomsById = new HashMap<>();
        rooms.findAllById(roomOfStay.values()).forEach(r -> roomsById.put(r.getId(), r));
        Map<UUID, GuestDirectory.GuestRef> refs = guests.refs(page.getContent().stream().map(Stay::getGuestId).toList());
        return page.map(s -> new StayRow(s, refs.get(s.getGuestId()), roomsById.get(roomOfStay.get(s.getId()))));
    }

    @Transactional
    public StayDetails get(UUID facilityId, UUID stayId) {
        workplace.staff(facilityId, "STAY_VIEW");
        Stay stay = stays.findByIdAndFacilityId(stayId, facilityId).orElseThrow(() -> new NotFoundException("stay"));
        List<RoomAssignment> history = assignments.findByStayIdOrderByStartedAt(stayId);
        Room current = assignments.findOpen(stayId).flatMap(a -> rooms.findById(a.getRoomId())).orElse(null);
        audit.record(AuditEntry.success("STAY_VIEWED", "STAY", stayId, facilityId, Map.of()));
        return new StayDetails(stay, guests.refs(List.of(stay.getGuestId())).get(stay.getGuestId()), current, history);
    }

    @Transactional(readOnly = true)
    public Map<UUID, Room> roomsOf(UUID facilityId, List<RoomAssignment> history) {
        Map<UUID, Room> map = new HashMap<>();
        rooms.findAllById(history.stream().map(RoomAssignment::getRoomId).distinct().toList())
                .stream().filter(r -> r.getFacilityId().equals(facilityId)).forEach(r -> map.put(r.getId(), r));
        return map;
    }

    @Transactional(readOnly = true)
    public Occupancy occupancy(UUID facilityId) {
        workplace.staff(facilityId, "OCCUPANCY_VIEW");
        long inService = rooms.findByFacilityIdOrderByRoomNumber(facilityId).stream()
                .filter(r -> r.getStatus() == RoomStatus.AVAILABLE).count();
        long occupied = assignments.occupantsByRoom(facilityId).size();
        long inHouse = stays.countByFacilityIdAndStatus(facilityId, StayStatus.IN_HOUSE);
        long overdue = stays.findByFacilityIdAndStatus(facilityId, StayStatus.IN_HOUSE, Pageable.unpaged())
                .stream().filter(s -> s.getExpectedCheckOutDate().isBefore(today())).count();
        return new Occupancy(inService, occupied, inHouse, overdue);
    }

    // ---- Helpers ---------------------------------------------------------------------------------

    public static LocalDate today() {
        return LocalDate.now(RoomNights.RWANDA);
    }

    private Instant requiredEventTime(Instant requested, Instant now, String field) {
        if (requested == null) {
            throw new FieldValidationException(field, "Enter the time.");
        }
        return eventTime(requested, now, field);
    }

    private Instant eventTime(Instant requested, Instant now, String field) {
        if (requested == null) {
            return now;
        }
        if (requested.isAfter(now.plus(CLOCK_TOLERANCE))) {
            throw new FieldValidationException(field, "The time cannot be in the future.");
        }
        if (requested.isBefore(now.minus(Duration.ofHours(properties.maxBackdateHours())))) {
            throw new FieldValidationException(field, "Events older than " + properties.maxBackdateHours()
                    + " hours cannot be recorded here. Contact the platform administrator.");
        }
        return requested;
    }

    private boolean isLate(Instant eventAt, Instant recordedAt) {
        return Duration.between(eventAt, recordedAt).toMinutes() > properties.lateEntryAfterMinutes();
    }

    private Room lockRoomWithSpace(UUID facilityId, UUID roomId) {
        Room room = rooms.lockByIdAndFacilityId(roomId, facilityId)
                .orElseThrow(() -> new FieldValidationException("roomId", "Choose a room of this facility."));
        if (room.getStatus() != RoomStatus.AVAILABLE) {
            throw new FieldValidationException("roomId", "This room is not available.");
        }
        if (assignments.countOccupants(room.getId()) >= room.getMaxOccupancy()) {
            throw new ConflictException("room.full", "This room is full (maximum " + room.getMaxOccupancy() + " guests).");
        }
        return room;
    }

    private Stay inHouse(UUID facilityId, UUID stayId, long expectedVersion) {
        Stay stay = stays.findByIdAndFacilityId(stayId, facilityId).orElseThrow(() -> new NotFoundException("stay"));
        requireVersion(stay, expectedVersion);
        if (stay.getStatus() != StayStatus.IN_HOUSE) {
            throw new BusinessRuleException("stay.not-in-house", "This stay is no longer in house.");
        }
        return stay;
    }

    private static void requireVersion(Stay stay, long expectedVersion) {
        if (stay.getVersion() == null || stay.getVersion() != expectedVersion) {
            throw new ConflictException("stay.stale", "This stay was changed by someone else. Reload and try again.");
        }
    }

    /** Bumps the version at commit so concurrent edits of the stay (room change vs. check-out) conflict. */
    private Stay touch(Stay stay) {
        entityManager.lock(stay, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        return stay;
    }

    private static RuntimeException overlap(DataIntegrityViolationException e) {
        String message = String.valueOf(e.getMostSpecificCause().getMessage());
        if (message.contains("stays_no_overlap_per_guest")) {
            return new ConflictException("stay.overlap",
                    "This guest already has a stay at this facility during that time.");
        }
        if (message.contains("room_assignments_no_overlap_per_stay")) {
            return new ConflictException("stay.room-overlap", "The stay already has a room during that time.");
        }
        return e;
    }
}
