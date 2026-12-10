package rw.ragis.accommodation.internal.app;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import rw.ragis.accommodation.internal.domain.BusinessRepresentativeRepository;
import rw.ragis.accommodation.internal.domain.Facility;
import rw.ragis.accommodation.internal.domain.FacilityRole;
import rw.ragis.accommodation.internal.domain.FacilityStaff;
import rw.ragis.accommodation.internal.domain.FacilityStaffRepository;
import rw.ragis.security.Institution;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;

/**
 * Central authorization policy for the accommodation registry (RBAC + ABAC). Every service
 * operation asks this policy; controllers' {@code @PreAuthorize} checks are only a first, coarse
 * filter. Rules:
 *
 * <ul>
 *   <li><b>Hotel users</b> see only facilities they are actively assigned to.</li>
 *   <li><b>RNP users</b> see facilities inside their jurisdiction (none if jurisdiction is unset).</li>
 *   <li><b>RRA users and platform administrators</b> see the whole registry. The registry holds no
 *       guest data; guest data is governed by separate policies.</li>
 *   <li><b>Verification</b> (activate, reject, suspend, close, licence decisions) requires a
 *       configured verifier role <em>and</em> jurisdiction over the facility.</li>
 * </ul>
 */
@Component
public class FacilityAccessPolicy {

    private static final Set<RagisRole> HOTEL_ROLES = EnumSet.of(RagisRole.HOTEL_MANAGER, RagisRole.HOTEL_RECEPTIONIST);
    private static final Set<RagisRole> RNP_ROLES = EnumSet.of(RagisRole.RNP_OFFICER, RagisRole.RNP_SUPERVISOR);
    private static final Set<RagisRole> NATIONAL_REGISTRY_ROLES =
            EnumSet.of(RagisRole.RRA_ANALYST, RagisRole.RRA_SUPERVISOR, RagisRole.PLATFORM_ADMIN);

    /** What part of the registry a principal may list. */
    public sealed interface Scope {
        record All() implements Scope {
        }

        record Nothing() implements Scope {
        }

        record Facilities(Set<UUID> ids) implements Scope {
        }

        record Districts(Set<String> codes) implements Scope {
        }
    }

    private final FacilityStaffRepository staff;
    private final BusinessRepresentativeRepository representatives;
    private final ReferenceData reference;
    private final AccommodationProperties properties;

    FacilityAccessPolicy(FacilityStaffRepository staff, BusinessRepresentativeRepository representatives,
                         ReferenceData reference, AccommodationProperties properties) {
        this.staff = staff;
        this.representatives = representatives;
        this.reference = reference;
        this.properties = properties;
    }

    public Scope scopeFor(RagisPrincipal p) {
        if (p.hasAnyRole(NATIONAL_REGISTRY_ROLES)) {
            return new Scope.All();
        }
        if (p.isInstitution(Institution.RNP) && p.hasAnyRole(RNP_ROLES)) {
            Optional<Set<String>> codes = reference.districtCodesIn(p.jurisdiction());
            return codes.<Scope>map(Scope.Districts::new).orElseGet(Scope.All::new);
        }
        if (p.isInstitution(Institution.HOTEL) && p.hasAnyRole(HOTEL_ROLES)) {
            return new Scope.Facilities(staff.findByUserSubjectAndActiveTrue(p.subject()).stream()
                    .map(FacilityStaff::getFacilityId).collect(Collectors.toUnmodifiableSet()));
        }
        return new Scope.Nothing();
    }

    public boolean canView(RagisPrincipal p, Facility facility) {
        return switch (scopeFor(p)) {
            case Scope.All all -> true;
            case Scope.Nothing nothing -> false;
            case Scope.Facilities f -> f.ids().contains(facility.getId());
            case Scope.Districts d -> d.codes().contains(facility.getDistrictCode());
        };
    }

    /** Facility manager: HOTEL_MANAGER realm role plus an active FACILITY_MANAGER assignment. */
    public boolean isFacilityManager(RagisPrincipal p, UUID facilityId) {
        return p.isInstitution(Institution.HOTEL) && p.hasRole(RagisRole.HOTEL_MANAGER)
                && staff.findByFacilityIdAndUserSubjectAndActiveTrue(facilityId, p.subject())
                .filter(s -> s.getFacilityRole() == FacilityRole.FACILITY_MANAGER).isPresent();
    }

    /** Staff assignments may be managed by the facility manager or a platform administrator. */
    public boolean canManageStaff(RagisPrincipal p, UUID facilityId) {
        return p.hasRole(RagisRole.PLATFORM_ADMIN) || isFacilityManager(p, facilityId);
    }

    public boolean canVerify(RagisPrincipal p, Facility facility) {
        if (!p.hasAnyRole(properties.verifierRoles())) {
            return false;
        }
        return reference.district(facility.getDistrictCode())
                .map(d -> p.jurisdiction().covers(d.provinceName(), d.name()))
                .orElse(false);
    }

    /** Registering facilities for a business: its representative (hotel manager) or a platform admin. */
    public boolean canActForBusiness(RagisPrincipal p, UUID businessId) {
        if (p.hasRole(RagisRole.PLATFORM_ADMIN)) {
            return true;
        }
        return p.isInstitution(Institution.HOTEL) && p.hasRole(RagisRole.HOTEL_MANAGER)
                && representatives.existsByBusinessIdAndUserSubjectAndActiveTrue(businessId, p.subject());
    }

    /** Business visibility: national registry roles see all; hotel managers see businesses they represent. */
    public Optional<Set<UUID>> visibleBusinessIds(RagisPrincipal p) {
        if (p.hasAnyRole(NATIONAL_REGISTRY_ROLES)) {
            return Optional.empty();
        }
        if (p.isInstitution(Institution.HOTEL) && p.hasRole(RagisRole.HOTEL_MANAGER)) {
            return Optional.of(representatives.findByUserSubjectAndActiveTrue(p.subject()).stream()
                    .map(r -> r.getBusinessId()).collect(Collectors.toUnmodifiableSet()));
        }
        return Optional.of(Set.of());
    }
}
