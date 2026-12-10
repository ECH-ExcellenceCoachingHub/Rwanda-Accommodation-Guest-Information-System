package rw.ragis.accommodation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import rw.ragis.security.RagisPrincipal;

/**
 * Public API of the accommodation module for modules that act <em>at</em> a facility (guest
 * registration, stays, reporting): which facilities a hotel user currently works at.
 *
 * <p>Only an active staff assignment plus a hotel role grants a workplace. Institutional roles
 * (RNP, RRA, platform administration) never obtain a workplace through this API - their access to
 * guest data is governed by separate, approval-based policies.
 */
public interface FacilityWorkplaces {

    /** The facility, if {@code principal} is currently assigned to it as hotel staff. */
    Optional<Workplace> workplace(RagisPrincipal principal, UUID facilityId);

    /** All facilities {@code principal} is currently assigned to. */
    List<Workplace> workplaces(RagisPrincipal principal);

    /**
     * @param operational true when the facility is ACTIVE and may register guests
     * @param manager     true when the user is the facility's manager (not only reception staff)
     * @param declaredRoomCount rooms declared in the registry (upper bound for the room inventory)
     */
    record Workplace(UUID facilityId, String facilityCode, String name, String status, boolean operational,
                     boolean manager, int declaredRoomCount) {
    }
}
