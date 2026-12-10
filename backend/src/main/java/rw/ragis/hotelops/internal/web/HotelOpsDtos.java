package rw.ragis.hotelops.internal.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import rw.ragis.hotelops.internal.domain.RoomStatus;
import rw.ragis.hotelops.internal.domain.StayPurpose;
import rw.ragis.hotelops.internal.domain.StayStatus;

/** Request and response contracts of the hotel operations API. */
final class HotelOpsDtos {

    private HotelOpsDtos() {
    }

    // ---- Requests ------------------------------------------------------------------------------

    record CreateRoomCategoryRequest(@NotBlank @Size(max = 100) String name, @Size(max = 500) String description,
                                     @Min(1) @Max(20) int maxOccupancy) {
    }

    record CreateRoomRequest(@NotNull UUID categoryId,
                             @NotBlank @Size(max = 16) @Pattern(regexp = "^[A-Za-z0-9-]+$",
                                     message = "may contain letters, digits and dashes") String roomNumber,
                             @Size(max = 16) String floor, @Min(1) @Max(20) Integer maxOccupancy) {
    }

    record UpdateRoomCategoryRequest(@NotNull Long version, @NotBlank @Size(max = 100) String name,
                                     @Size(max = 500) String description, @Min(1) @Max(20) int maxOccupancy,
                                     boolean active) {
    }

    /** {@code checkedOutAt} is required for checked-out stays and must be empty for stays in house. */
    record CorrectStayTimesRequest(@NotNull Long version, @NotNull Instant checkedInAt, Instant checkedOutAt,
                                   @NotBlank @Size(min = 5, max = 500) String reason) {
    }

    record RoomStatusRequest(@NotNull Long version, @NotNull RoomStatus status) {
    }

    /** {@code checkedInAt} defaults to now; earlier times are recorded as late entries. */
    record CheckInRequest(@NotNull UUID guestId, @NotNull UUID roomId, @NotNull LocalDate expectedCheckOutDate,
                          @NotNull StayPurpose purpose, Instant checkedInAt) {
    }

    record RoomChangeRequest(@NotNull Long version, @NotNull UUID roomId,
                             @NotBlank @Size(min = 3, max = 500) String reason) {
    }

    record CheckOutRequest(@NotNull Long version, Instant checkedOutAt) {
    }

    record ExtendStayRequest(@NotNull Long version, @NotNull LocalDate expectedCheckOutDate) {
    }

    record VoidStayRequest(@NotNull Long version, @NotBlank @Size(min = 5, max = 500) String reason) {
    }

    // ---- Responses -----------------------------------------------------------------------------

    record RoomCategoryView(UUID id, Long version, String name, String description, int maxOccupancy, boolean active) {
    }

    record RoomView(UUID id, Long version, String roomNumber, String floor, UUID categoryId, String categoryName,
                    int maxOccupancy, RoomStatus status, long occupants, boolean hasSpace) {
    }

    record GuestRefView(UUID id, String displayName, String documentType, String issuingCountry,
                        String documentNumberMasked, String nationality, String verificationStatus) {
    }

    record RoomRefView(UUID id, String roomNumber) {
    }

    /**
     * @param roomNights nights so far (in house) or in total (checked out), on Kigali calendar dates
     * @param overdue    in house past the expected check-out date
     */
    record StayView(UUID id, Long version, StayStatus status, StayPurpose purpose, GuestRefView guest,
                    RoomRefView currentRoom, Instant checkedInAt, boolean lateEntry, LocalDate expectedCheckOutDate,
                    Instant checkedOutAt, long roomNights, boolean overdue, String voidReason, Instant voidedAt) {
    }

    record RoomAssignmentView(UUID id, RoomRefView room, Instant startedAt, Instant endedAt, String changeReason,
                              boolean voided) {
    }

    record StayCorrectionView(UUID id, Instant previousCheckedInAt, Instant previousCheckedOutAt, Instant checkedInAt,
                              Instant checkedOutAt, String reason, Instant correctedAt) {
    }

    record StayDetailView(StayView stay, List<RoomAssignmentView> rooms, List<StayCorrectionView> corrections) {
    }

    record OccupancyView(long roomsInService, long roomsOccupied, long guestsInHouse, long overdue) {
    }
}
