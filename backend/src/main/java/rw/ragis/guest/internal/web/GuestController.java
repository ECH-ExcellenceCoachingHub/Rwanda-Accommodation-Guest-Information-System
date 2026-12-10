package rw.ragis.guest.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.accommodation.FacilityWorkplaces;
import rw.ragis.guest.internal.app.Countries;
import rw.ragis.guest.internal.app.GuestService;
import rw.ragis.guest.internal.app.GuestService.Registration;
import rw.ragis.guest.internal.domain.Guest;
import rw.ragis.guest.internal.web.GuestDtos.CorrectIdentityRequest;
import rw.ragis.guest.internal.web.GuestDtos.CountryView;
import rw.ragis.guest.internal.web.GuestDtos.GuestRegistrationResponse;
import rw.ragis.guest.internal.web.GuestDtos.GuestSummary;
import rw.ragis.guest.internal.web.GuestDtos.GuestView;
import rw.ragis.guest.internal.web.GuestDtos.RegisterGuestRequest;
import rw.ragis.guest.internal.web.GuestDtos.UpdateContactRequest;
import rw.ragis.guest.internal.web.GuestDtos.VerificationRecordView;
import rw.ragis.guest.internal.web.GuestDtos.WorkplaceView;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.security.CurrentUser;
import rw.ragis.shared.web.PageResponse;
import rw.ragis.shared.web.SortPolicy;

/**
 * Guest identity API for hotel staff. Every guest route is scoped to a facility the caller works
 * at; the service enforces the assignment, the role annotation is only a first filter.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Guest identity")
@PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'HOTEL_RECEPTIONIST')")
class GuestController {

    private static final SortPolicy SORT = new SortPolicy(Map.of(), Sort.unsorted());

    private final GuestService guests;
    private final GuestViews views;
    private final FacilityWorkplaces workplaces;
    private final CurrentUser currentUser;

    GuestController(GuestService guests, GuestViews views, FacilityWorkplaces workplaces, CurrentUser currentUser) {
        this.guests = guests;
        this.views = views;
        this.workplaces = workplaces;
        this.currentUser = currentUser;
    }

    @GetMapping("/workplaces")
    @Operation(summary = "Facilities the caller currently works at (guest registration is possible at operational ones)")
    List<WorkplaceView> workplaces() {
        return workplaces.workplaces(currentUser.get()).stream()
                .map(w -> new WorkplaceView(w.facilityId(), w.facilityCode(), w.name(), w.status(), w.operational(),
                        w.manager(), w.declaredRoomCount()))
                .toList();
    }

    @PostMapping("/facilities/{facilityId}/guests")
    @Operation(summary = "Register a guest by identity document, or link the existing record when the details match")
    ResponseEntity<GuestRegistrationResponse> register(@PathVariable UUID facilityId,
                                                       @Valid @RequestBody RegisterGuestRequest request) {
        Registration result = guests.register(facilityId, request.identity().toIdentity(),
                request.contact() == null ? null : request.contact().toContact());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(views.registration(facilityId, result, result.created() ? "CREATED" : "LINKED_EXISTING"));
    }

    @GetMapping("/facilities/{facilityId}/guests")
    @Operation(summary = "Guests registered at the facility, optionally filtered by name")
    PageResponse<GuestSummary> search(@PathVariable UUID facilityId, @RequestParam(required = false) String name,
                                      @ParameterObject Pageable pageable) {
        Page<Guest> page = guests.search(facilityId, name == null ? null : name.substring(0, Math.min(name.length(), 100)),
                SORT.apply(pageable));
        return PageResponse.of(page, views::summary);
    }

    @GetMapping("/facilities/{facilityId}/guests/by-document")
    @Operation(summary = "Find a guest registered at the facility by identity document (exact match)")
    GuestView byDocument(@PathVariable UUID facilityId, @RequestParam IdentityDocumentType documentType,
                         @RequestParam String issuingCountry, @RequestParam String documentNumber) {
        Guest guest = guests.findByDocument(facilityId, documentType, issuingCountry, documentNumber);
        return views.guest(facilityId, guest);
    }

    @GetMapping("/facilities/{facilityId}/guests/{guestId}")
    GuestView get(@PathVariable UUID facilityId, @PathVariable UUID guestId) {
        return views.guest(facilityId, guests.view(facilityId, guestId));
    }

    @GetMapping("/facilities/{facilityId}/guests/{guestId}/verifications")
    List<VerificationRecordView> verifications(@PathVariable UUID facilityId, @PathVariable UUID guestId) {
        return guests.verificationHistory(facilityId, guestId).stream().map(views::verificationRecord).toList();
    }

    @PostMapping("/facilities/{facilityId}/guests/{guestId}/verification")
    @Operation(summary = "Verify the identity again (e.g. after the service was unavailable)")
    GuestRegistrationResponse reverify(@PathVariable UUID facilityId, @PathVariable UUID guestId) {
        return views.registration(facilityId, guests.reverify(facilityId, guestId), "UPDATED");
    }

    @PutMapping("/facilities/{facilityId}/guests/{guestId}/identity")
    @Operation(summary = "Correct the personal details of an unverified record and verify again")
    GuestRegistrationResponse correct(@PathVariable UUID facilityId, @PathVariable UUID guestId,
                                      @Valid @RequestBody CorrectIdentityRequest request) {
        return views.registration(facilityId,
                guests.correctIdentity(facilityId, guestId, request.version(), request.toIdentity()), "UPDATED");
    }

    @PutMapping("/facilities/{facilityId}/guests/{guestId}/contact")
    GuestView updateContact(@PathVariable UUID facilityId, @PathVariable UUID guestId,
                            @Valid @RequestBody UpdateContactRequest request) {
        return views.guest(facilityId,
                guests.updateContact(facilityId, guestId, request.version(), request.contact().toContact()));
    }
}

/** Non-sensitive reference data for guest forms; available to any signed-in user. */
@RestController
@RequestMapping("/api/v1/reference")
@Tag(name = "Reference data")
class CountryController {

    private final Countries countries;

    CountryController(Countries countries) {
        this.countries = countries;
    }

    @GetMapping("/countries")
    List<CountryView> countries() {
        return countries.all().stream().map(c -> new CountryView(c.code(), c.name())).toList();
    }
}
