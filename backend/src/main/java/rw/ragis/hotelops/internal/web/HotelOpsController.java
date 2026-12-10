package rw.ragis.hotelops.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.guest.GuestDirectory.GuestRef;
import rw.ragis.hotelops.internal.app.RoomNights;
import rw.ragis.hotelops.internal.app.RoomService;
import rw.ragis.hotelops.internal.app.RoomService.RoomWithOccupancy;
import rw.ragis.hotelops.internal.app.StayService;
import rw.ragis.hotelops.internal.app.StayService.StayDetails;
import rw.ragis.hotelops.internal.domain.Room;
import rw.ragis.hotelops.internal.domain.RoomCategory;
import rw.ragis.hotelops.internal.domain.Stay;
import rw.ragis.hotelops.internal.domain.StayStatus;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.CheckInRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.CheckOutRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.CreateRoomCategoryRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.CorrectStayTimesRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.CreateRoomRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.ExtendStayRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.GuestRefView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.OccupancyView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.RoomAssignmentView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.RoomCategoryView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.RoomChangeRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.RoomRefView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.RoomStatusRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.RoomView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.StayCorrectionView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.StayDetailView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.UpdateRoomCategoryRequest;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.StayView;
import rw.ragis.hotelops.internal.web.HotelOpsDtos.VoidStayRequest;
import rw.ragis.shared.web.PageResponse;
import rw.ragis.shared.web.SortPolicy;

/**
 * Room inventory and stays at a facility, for its staff. The services enforce the facility
 * assignment (and the manager role where needed); the annotation is only a first filter.
 */
@RestController
@RequestMapping("/api/v1/facilities/{facilityId}")
@Tag(name = "Hotel operations")
@PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'HOTEL_RECEPTIONIST')")
class HotelOpsController {

    private static final SortPolicy STAY_SORT = new SortPolicy(
            Map.of("checkedInAt", "checkedInAt", "expectedCheckOutDate", "expectedCheckOutDate"),
            Sort.by(Sort.Direction.DESC, "checkedInAt"));

    private final RoomService roomService;
    private final StayService stayService;

    HotelOpsController(RoomService roomService, StayService stayService) {
        this.roomService = roomService;
        this.stayService = stayService;
    }

    // ---- Rooms ---------------------------------------------------------------------------------

    @GetMapping("/room-categories")
    List<RoomCategoryView> categories(@PathVariable UUID facilityId) {
        return roomService.categories(facilityId).stream().map(HotelOpsController::category).toList();
    }

    @PostMapping("/room-categories")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a room category (facility manager)")
    RoomCategoryView createCategory(@PathVariable UUID facilityId, @Valid @RequestBody CreateRoomCategoryRequest request) {
        return category(roomService.createCategory(facilityId, request.name(), request.description(), request.maxOccupancy()));
    }

    @PutMapping("/room-categories/{categoryId}")
    @Operation(summary = "Rename, re-describe or (de)activate a room category (facility manager)")
    RoomCategoryView updateCategory(@PathVariable UUID facilityId, @PathVariable UUID categoryId,
                                    @Valid @RequestBody UpdateRoomCategoryRequest request) {
        return category(roomService.updateCategory(facilityId, categoryId, request.version(), request.name(),
                request.description(), request.maxOccupancy(), request.active()));
    }

    @GetMapping("/rooms")
    @Operation(summary = "Rooms with current occupancy")
    List<RoomView> rooms(@PathVariable UUID facilityId) {
        return roomService.rooms(facilityId).stream().map(HotelOpsController::room).toList();
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a room (facility manager); limited to the declared room count")
    RoomView createRoom(@PathVariable UUID facilityId, @Valid @RequestBody CreateRoomRequest request) {
        Room room = roomService.createRoom(facilityId, request.categoryId(), request.roomNumber(), request.floor(),
                request.maxOccupancy());
        return roomService.rooms(facilityId).stream().filter(r -> r.room().getId().equals(room.getId()))
                .map(HotelOpsController::room).findFirst().orElseThrow();
    }

    @PutMapping("/rooms/{roomId}/status")
    @Operation(summary = "Set a room AVAILABLE, OUT_OF_SERVICE or RETIRED (facility manager)")
    RoomView roomStatus(@PathVariable UUID facilityId, @PathVariable UUID roomId,
                        @Valid @RequestBody RoomStatusRequest request) {
        roomService.changeStatus(facilityId, roomId, request.version(), request.status());
        return roomService.rooms(facilityId).stream().filter(r -> r.room().getId().equals(roomId))
                .map(HotelOpsController::room).findFirst().orElseThrow();
    }

    // ---- Stays ---------------------------------------------------------------------------------

    @GetMapping("/occupancy")
    OccupancyView occupancy(@PathVariable UUID facilityId) {
        StayService.Occupancy o = stayService.occupancy(facilityId);
        return new OccupancyView(o.roomsInService(), o.roomsOccupied(), o.guestsInHouse(), o.overdue());
    }

    @GetMapping("/stays")
    @Operation(summary = "Stays at the facility, filtered by status or guest")
    PageResponse<StayView> stays(@PathVariable UUID facilityId, @RequestParam(required = false) StayStatus status,
                                 @RequestParam(required = false) UUID guestId, @ParameterObject Pageable pageable) {
        return PageResponse.of(stayService.list(facilityId, status, guestId, STAY_SORT.apply(pageable)),
                row -> stay(row.stay(), row.guest(), row.currentRoom()));
    }

    @PostMapping("/stays")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Check a registered guest in to a room")
    StayDetailView checkIn(@PathVariable UUID facilityId, @Valid @RequestBody CheckInRequest request) {
        Stay stay = stayService.checkIn(facilityId, request.guestId(), request.roomId(), request.checkedInAt(),
                request.expectedCheckOutDate(), request.purpose());
        return detail(facilityId, stay.getId());
    }

    @GetMapping("/stays/{stayId}")
    StayDetailView get(@PathVariable UUID facilityId, @PathVariable UUID stayId) {
        return detail(facilityId, stayId);
    }

    @PostMapping("/stays/{stayId}/room-change")
    StayDetailView changeRoom(@PathVariable UUID facilityId, @PathVariable UUID stayId,
                              @Valid @RequestBody RoomChangeRequest request) {
        stayService.changeRoom(facilityId, stayId, request.version(), request.roomId(), request.reason());
        return detail(facilityId, stayId);
    }

    @PostMapping("/stays/{stayId}/check-out")
    StayDetailView checkOut(@PathVariable UUID facilityId, @PathVariable UUID stayId,
                            @Valid @RequestBody CheckOutRequest request) {
        stayService.checkOut(facilityId, stayId, request.version(), request.checkedOutAt());
        return detail(facilityId, stayId);
    }

    @PutMapping("/stays/{stayId}/expected-check-out")
    StayDetailView extend(@PathVariable UUID facilityId, @PathVariable UUID stayId,
                          @Valid @RequestBody ExtendStayRequest request) {
        stayService.extend(facilityId, stayId, request.version(), request.expectedCheckOutDate());
        return detail(facilityId, stayId);
    }

    @PutMapping("/stays/{stayId}/times")
    @Operation(summary = "Correct recorded check-in/check-out times (facility manager); previous values are kept")
    StayDetailView correctTimes(@PathVariable UUID facilityId, @PathVariable UUID stayId,
                                @Valid @RequestBody CorrectStayTimesRequest request) {
        stayService.correctTimes(facilityId, stayId, request.version(), request.checkedInAt(), request.checkedOutAt(),
                request.reason());
        return detail(facilityId, stayId);
    }

    @PostMapping("/stays/{stayId}/void")
    @Operation(summary = "Void a check-in recorded in error (facility manager); the record is kept")
    StayDetailView voidStay(@PathVariable UUID facilityId, @PathVariable UUID stayId,
                            @Valid @RequestBody VoidStayRequest request) {
        stayService.voidStay(facilityId, stayId, request.version(), request.reason());
        return detail(facilityId, stayId);
    }

    // ---- Mapping -------------------------------------------------------------------------------

    private StayDetailView detail(UUID facilityId, UUID stayId) {
        StayDetails d = stayService.get(facilityId, stayId);
        Map<UUID, Room> roomsById = stayService.roomsOf(facilityId, d.rooms());
        List<RoomAssignmentView> history = d.rooms().stream().map(a -> new RoomAssignmentView(a.getId(),
                ref(roomsById.get(a.getRoomId())), a.getStartedAt(), a.getEndedAt(), a.getChangeReason(), a.isVoided()))
                .toList();
        List<StayCorrectionView> corrections = stayService.corrections(facilityId, stayId).stream()
                .map(c -> new StayCorrectionView(c.getId(), c.getPreviousCheckedInAt(), c.getPreviousCheckedOutAt(),
                        c.getCheckedInAt(), c.getCheckedOutAt(), c.getReason(), c.getCorrectedAt()))
                .toList();
        return new StayDetailView(stay(d.stay(), d.guest(), d.currentRoom()), history, corrections);
    }

    private static StayView stay(Stay s, GuestRef guest, Room room) {
        LocalDate today = StayService.today();
        boolean inHouse = s.getStatus() == StayStatus.IN_HOUSE;
        long nights = s.getStatus() == StayStatus.VOIDED ? 0 : RoomNights.count(s.getCheckedInAt(), s.getCheckedOutAt(), today);
        return new StayView(s.getId(), s.getVersion(), s.getStatus(), s.getPurpose(), guest == null ? null
                : new GuestRefView(guest.id(), guest.displayName(), guest.documentType(), guest.issuingCountry(),
                guest.documentNumberMasked(), guest.nationality(), guest.verificationStatus()),
                ref(room), s.getCheckedInAt(), s.isLateEntry(), s.getExpectedCheckOutDate(), s.getCheckedOutAt(), nights,
                inHouse && s.getExpectedCheckOutDate().isBefore(today), s.getVoidReason(), s.getVoidedAt());
    }

    private static RoomRefView ref(Room room) {
        return room == null ? null : new RoomRefView(room.getId(), room.getRoomNumber());
    }

    private static RoomCategoryView category(RoomCategory c) {
        return new RoomCategoryView(c.getId(), c.getVersion(), c.getName(), c.getDescription(), c.getMaxOccupancy(), c.isActive());
    }

    private static RoomView room(RoomWithOccupancy r) {
        Room room = r.room();
        return new RoomView(room.getId(), room.getVersion(), room.getRoomNumber(), room.getFloor(), room.getCategoryId(),
                r.category() == null ? null : r.category().getName(), room.getMaxOccupancy(), room.getStatus(),
                r.occupants(), room.getStatus() == rw.ragis.hotelops.internal.domain.RoomStatus.AVAILABLE
                && r.occupants() < room.getMaxOccupancy());
    }
}
