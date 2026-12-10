package rw.ragis.hotelops.internal.app;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.hotelops.internal.app.HotelWorkplace.Actor;
import rw.ragis.hotelops.internal.domain.Room;
import rw.ragis.hotelops.internal.domain.RoomAssignmentRepository;
import rw.ragis.hotelops.internal.domain.RoomCategory;
import rw.ragis.hotelops.internal.domain.RoomCategoryRepository;
import rw.ragis.hotelops.internal.domain.RoomRepository;
import rw.ragis.hotelops.internal.domain.RoomStatus;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.NotFoundException;

/**
 * Room inventory of a facility. Staff may view it; only the facility manager changes it. The number
 * of rooms in use may not exceed the rooms declared in the facility registry (assumption A-13):
 * the declaration is what institutions rely on, so it must be updated first.
 */
@Service
public class RoomService {

    public record RoomWithOccupancy(Room room, RoomCategory category, long occupants) {
    }

    private final RoomCategoryRepository categories;
    private final RoomRepository rooms;
    private final RoomAssignmentRepository assignments;
    private final HotelWorkplace workplace;
    private final AuditRecorder audit;

    RoomService(RoomCategoryRepository categories, RoomRepository rooms, RoomAssignmentRepository assignments,
                HotelWorkplace workplace, AuditRecorder audit) {
        this.categories = categories;
        this.rooms = rooms;
        this.assignments = assignments;
        this.workplace = workplace;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<RoomCategory> categories(UUID facilityId) {
        workplace.staff(facilityId, "ROOM_CATEGORIES_VIEW");
        return categories.findByFacilityIdOrderByName(facilityId);
    }

    @Transactional
    public RoomCategory createCategory(UUID facilityId, String name, String description, int maxOccupancy) {
        Actor actor = workplace.manager(facilityId, "ROOM_CATEGORY_CREATE");
        String clean = name.strip();
        if (categories.existsByFacilityIdAndNameIgnoreCase(facilityId, clean)) {
            throw new FieldValidationException("name", "A room category with this name already exists.");
        }
        RoomCategory category = categories.save(new RoomCategory(facilityId, clean,
                description == null || description.isBlank() ? null : description.strip(), maxOccupancy,
                actor.subject()));
        audit.record(AuditEntry.success("ROOM_CATEGORY_CREATED", "ROOM_CATEGORY", category.getId(), facilityId,
                Map.of("maxOccupancy", maxOccupancy)));
        return category;
    }

    /**
     * Renames, re-describes or (de)activates a category. A deactivated category takes no new rooms;
     * existing rooms keep their own maximum occupancy, which is not changed here.
     */
    @Transactional
    public RoomCategory updateCategory(UUID facilityId, UUID categoryId, long expectedVersion, String name,
                                       String description, int maxOccupancy, boolean active) {
        Actor actor = workplace.manager(facilityId, "ROOM_CATEGORY_UPDATE");
        RoomCategory category = categories.findByIdAndFacilityId(categoryId, facilityId)
                .orElseThrow(() -> new NotFoundException("room category"));
        if (category.getVersion() == null || category.getVersion() != expectedVersion) {
            throw new ConflictException("room-category.stale",
                    "This category was changed by someone else. Reload and try again.");
        }
        String clean = name.strip();
        if (categories.existsByFacilityIdAndNameIgnoreCaseAndIdNot(facilityId, clean, categoryId)) {
            throw new FieldValidationException("name", "A room category with this name already exists.");
        }
        boolean wasActive = category.isActive();
        category.update(clean, description == null || description.isBlank() ? null : description.strip(), maxOccupancy,
                active, actor.subject());
        audit.record(AuditEntry.success("ROOM_CATEGORY_UPDATED", "ROOM_CATEGORY", categoryId, facilityId,
                Map.of("maxOccupancy", maxOccupancy, "active", active, "activeChanged", wasActive != active)));
        return category;
    }

    @Transactional(readOnly = true)
    public List<RoomWithOccupancy> rooms(UUID facilityId) {
        workplace.staff(facilityId, "ROOMS_VIEW");
        Map<UUID, RoomCategory> byId = new HashMap<>();
        categories.findByFacilityIdOrderByName(facilityId).forEach(c -> byId.put(c.getId(), c));
        Map<UUID, Long> occupants = new HashMap<>();
        for (Object[] row : assignments.occupantsByRoom(facilityId)) {
            occupants.put((UUID) row[0], (Long) row[1]);
        }
        return rooms.findByFacilityIdOrderByRoomNumber(facilityId).stream()
                .map(r -> new RoomWithOccupancy(r, byId.get(r.getCategoryId()), occupants.getOrDefault(r.getId(), 0L)))
                .toList();
    }

    @Transactional
    public Room createRoom(UUID facilityId, UUID categoryId, String roomNumber, String floor, Integer maxOccupancy) {
        Actor actor = workplace.manager(facilityId, "ROOM_CREATE");
        RoomCategory category = categories.findByIdAndFacilityId(categoryId, facilityId)
                .filter(RoomCategory::isActive)
                .orElseThrow(() -> new FieldValidationException("categoryId", "Choose a room category of this facility."));
        String number = roomNumber.strip();
        if (rooms.existsByFacilityIdAndRoomNumberIgnoreCase(facilityId, number)) {
            throw new FieldValidationException("roomNumber", "A room with this number already exists.");
        }
        long inUse = rooms.countByFacilityIdAndStatusNot(facilityId, RoomStatus.RETIRED);
        if (inUse >= actor.workplace().declaredRoomCount()) {
            throw new BusinessRuleException("room.exceeds-declared-count",
                    "The facility declares " + actor.workplace().declaredRoomCount() + " rooms. Update the declared "
                            + "room count in the facility profile before adding more rooms.");
        }
        int occupancy = maxOccupancy == null ? category.getMaxOccupancy() : maxOccupancy;
        Room room = rooms.save(new Room(facilityId, categoryId, number,
                floor == null || floor.isBlank() ? null : floor.strip(), occupancy, actor.subject()));
        audit.record(AuditEntry.success("ROOM_CREATED", "ROOM", room.getId(), facilityId, Map.of("maxOccupancy", occupancy)));
        return room;
    }

    /**
     * AVAILABLE and OUT_OF_SERVICE may be switched while the room is empty; RETIRED is final and
     * frees the room's place in the declared count.
     */
    @Transactional
    public Room changeStatus(UUID facilityId, UUID roomId, long expectedVersion, RoomStatus target) {
        Actor actor = workplace.manager(facilityId, "ROOM_STATUS_CHANGE");
        Room room = rooms.lockByIdAndFacilityId(roomId, facilityId).orElseThrow(() -> new NotFoundException("room"));
        if (room.getVersion() == null || room.getVersion() != expectedVersion) {
            throw new ConflictException("room.stale", "This room was changed by someone else. Reload and try again.");
        }
        if (room.getStatus() == RoomStatus.RETIRED) {
            throw new BusinessRuleException("room.retired", "A retired room cannot be changed.");
        }
        if (target == room.getStatus()) {
            return room;
        }
        if (target != RoomStatus.AVAILABLE && assignments.countOccupants(roomId) > 0) {
            throw new BusinessRuleException("room.occupied", "Move or check out the guests in this room first.");
        }
        RoomStatus from = room.getStatus();
        room.changeStatus(target, actor.subject());
        audit.record(AuditEntry.success("ROOM_STATUS_CHANGED", "ROOM", roomId, facilityId,
                Map.of("from", from.name(), "to", target.name())));
        return room;
    }
}
