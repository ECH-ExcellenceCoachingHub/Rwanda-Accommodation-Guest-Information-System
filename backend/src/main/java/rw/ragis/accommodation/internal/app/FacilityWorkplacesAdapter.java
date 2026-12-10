package rw.ragis.accommodation.internal.app;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.FacilityWorkplaces;
import rw.ragis.accommodation.internal.domain.Facility;
import rw.ragis.accommodation.internal.domain.FacilityRepository;
import rw.ragis.accommodation.internal.domain.FacilityRole;
import rw.ragis.accommodation.internal.domain.FacilityStaff;
import rw.ragis.accommodation.internal.domain.FacilityStaffRepository;
import rw.ragis.accommodation.internal.domain.FacilityStatus;
import rw.ragis.security.Institution;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;

@Component
class FacilityWorkplacesAdapter implements FacilityWorkplaces {

    private static final Set<RagisRole> HOTEL_ROLES = EnumSet.of(RagisRole.HOTEL_MANAGER, RagisRole.HOTEL_RECEPTIONIST);

    private final FacilityStaffRepository staff;
    private final FacilityRepository facilities;

    FacilityWorkplacesAdapter(FacilityStaffRepository staff, FacilityRepository facilities) {
        this.staff = staff;
        this.facilities = facilities;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Workplace> workplace(RagisPrincipal principal, UUID facilityId) {
        if (!isHotelStaff(principal)) {
            return Optional.empty();
        }
        return staff.findByFacilityIdAndUserSubjectAndActiveTrue(facilityId, principal.subject())
                .flatMap(assignment -> facilities.findById(facilityId).map(f -> toWorkplace(f, assignment, principal)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Workplace> workplaces(RagisPrincipal principal) {
        if (!isHotelStaff(principal)) {
            return List.of();
        }
        Map<UUID, FacilityStaff> assignments = staff.findByUserSubjectAndActiveTrue(principal.subject()).stream()
                .collect(Collectors.toMap(FacilityStaff::getFacilityId, Function.identity(), (a, b) -> a));
        return facilities.findAllById(assignments.keySet()).stream()
                .map(f -> toWorkplace(f, assignments.get(f.getId()), principal))
                .sorted(java.util.Comparator.comparing(Workplace::name))
                .toList();
    }

    private static boolean isHotelStaff(RagisPrincipal p) {
        return p.isInstitution(Institution.HOTEL) && p.hasAnyRole(HOTEL_ROLES);
    }

    private static Workplace toWorkplace(Facility f, FacilityStaff assignment, RagisPrincipal p) {
        boolean manager = assignment.getFacilityRole() == FacilityRole.FACILITY_MANAGER
                && p.hasRole(RagisRole.HOTEL_MANAGER);
        return new Workplace(f.getId(), f.getFacilityCode(), f.getName(), f.getStatus().name(),
                f.getStatus() == FacilityStatus.ACTIVE, manager, f.getDeclaredRoomCount());
    }
}
