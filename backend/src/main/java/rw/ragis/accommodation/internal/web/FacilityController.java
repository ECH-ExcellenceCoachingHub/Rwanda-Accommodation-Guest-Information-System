package rw.ragis.accommodation.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springdoc.core.annotations.ParameterObject;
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
import rw.ragis.accommodation.internal.app.FacilityLicenseService;
import rw.ragis.accommodation.internal.app.FacilityService;
import rw.ragis.accommodation.internal.app.FacilityStaffService;
import rw.ragis.accommodation.internal.domain.Facility;
import rw.ragis.accommodation.internal.domain.FacilityStatus;
import rw.ragis.accommodation.internal.web.AccommodationDtos.AssignStaffRequest;
import rw.ragis.accommodation.internal.web.AccommodationDtos.FacilityProfileRequest;
import rw.ragis.accommodation.internal.web.AccommodationDtos.FacilityView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.LicenseDecisionRequest;
import rw.ragis.accommodation.internal.web.AccommodationDtos.LicenseView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.StaffView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.StatusChangeView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.StatusTransitionRequest;
import rw.ragis.accommodation.internal.web.AccommodationDtos.SubmitLicenseRequest;
import rw.ragis.accommodation.internal.web.AccommodationDtos.UpdateFacilityRequest;
import rw.ragis.shared.web.PageResponse;
import rw.ragis.shared.web.SortPolicy;

/**
 * Facility registry API. Role annotations are a coarse first filter; the services apply the
 * attribute-based policy (facility assignment, jurisdiction) to every call.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Accommodation registry - facilities")
class FacilityController {

    private static final SortPolicy SORT = new SortPolicy(
            Map.of("name", "name", "facilityCode", "facilityCode", "status", "status", "createdAt", "createdAt"),
            Sort.by("name"));

    private final FacilityService facilities;
    private final FacilityLicenseService licenses;
    private final FacilityStaffService staff;
    private final AccommodationViews views;

    FacilityController(FacilityService facilities, FacilityLicenseService licenses, FacilityStaffService staff,
                       AccommodationViews views) {
        this.facilities = facilities;
        this.licenses = licenses;
        this.staff = staff;
        this.views = views;
    }

    @PostMapping("/businesses/{businessId}/facilities")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'PLATFORM_ADMIN')")
    @Operation(summary = "Register a facility (premises) for a business; starts PENDING_VERIFICATION")
    FacilityView register(@PathVariable UUID businessId, @Valid @RequestBody FacilityProfileRequest request) {
        return views.facility(facilities.register(businessId, request.toProfile()));
    }

    @GetMapping("/facilities")
    @Operation(summary = "Search facilities within the caller's access scope")
    PageResponse<FacilityView> search(@RequestParam(required = false) String q,
                                      @RequestParam(required = false) String districtCode,
                                      @RequestParam(required = false) String provinceCode,
                                      @RequestParam(required = false) FacilityStatus status,
                                      @RequestParam(required = false) String categoryCode,
                                      @RequestParam(required = false) UUID businessId,
                                      @ParameterObject Pageable pageable) {
        Page<Facility> page = facilities.search(new FacilityService.SearchFilter(q, districtCode, provinceCode,
                status, categoryCode, businessId), SORT.apply(pageable));
        return PageResponse.of(page, views.facilityMapper(page.getContent()));
    }

    record StatusCounts(Map<FacilityStatus, Long> byStatus, long total) {
    }

    @GetMapping("/facilities/statistics")
    @Operation(summary = "Facility counts by status within the caller's access scope")
    StatusCounts statistics() {
        Map<FacilityStatus, Long> counts = facilities.statusCounts();
        return new StatusCounts(counts, counts.values().stream().mapToLong(Long::longValue).sum());
    }

    @GetMapping("/facilities/{id}")
    FacilityView get(@PathVariable UUID id) {
        return views.facility(facilities.view(id));
    }

    @PutMapping("/facilities/{id}")
    @PreAuthorize("hasRole('HOTEL_MANAGER')")
    @Operation(summary = "Update the facility profile (optimistic locking via version)")
    FacilityView update(@PathVariable UUID id, @Valid @RequestBody UpdateFacilityRequest request) {
        return views.facility(facilities.updateProfile(id, request.version(), request.profile().toProfile()));
    }

    @PostMapping("/facilities/{id}/status-transitions")
    @Operation(summary = "Change facility lifecycle status (verification authority; resubmission by manager)")
    FacilityView transition(@PathVariable UUID id, @Valid @RequestBody StatusTransitionRequest request) {
        return views.facility(facilities.transition(id, request.targetStatus(), request.reason().strip()));
    }

    @GetMapping("/facilities/{id}/status-history")
    List<StatusChangeView> history(@PathVariable UUID id) {
        return facilities.history(id).stream().map(views::statusChange).toList();
    }

    @GetMapping("/facilities/{id}/licenses")
    List<LicenseView> licenses(@PathVariable UUID id) {
        return licenses.list(id).stream().map(views::license).toList();
    }

    @PostMapping("/facilities/{id}/licenses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('HOTEL_MANAGER')")
    LicenseView submitLicense(@PathVariable UUID id, @Valid @RequestBody SubmitLicenseRequest request) {
        return views.license(licenses.submit(id, new FacilityLicenseService.SubmitLicense(request.licenseType(),
                request.licenseNumber(), request.issuingAuthority(), request.issuedOn(), request.expiresOn())));
    }

    @PostMapping("/facilities/{id}/licenses/{licenseId}/decision")
    @Operation(summary = "Verify or reject a submitted licence (verification authority)")
    LicenseView decide(@PathVariable UUID id, @PathVariable UUID licenseId,
                       @Valid @RequestBody LicenseDecisionRequest request) {
        return views.license(licenses.decide(id, licenseId, request.decision(), request.note()));
    }

    @GetMapping("/facilities/{id}/staff")
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'PLATFORM_ADMIN')")
    List<StaffView> staff(@PathVariable UUID id) {
        return staff.list(id).stream().map(views::staff).toList();
    }

    @PostMapping("/facilities/{id}/staff")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'PLATFORM_ADMIN')")
    StaffView assignStaff(@PathVariable UUID id, @Valid @RequestBody AssignStaffRequest request) {
        return views.staff(staff.assign(id, request.userSubject(), request.displayName().strip(),
                request.facilityRole()));
    }

    @PostMapping("/facilities/{id}/staff/{assignmentId}/revocation")
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'PLATFORM_ADMIN')")
    StaffView revokeStaff(@PathVariable UUID id, @PathVariable UUID assignmentId) {
        return views.staff(staff.revoke(id, assignmentId));
    }
}
