package rw.ragis.accommodation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import rw.ragis.security.RagisPrincipal;

/**
 * What any module may say about a facility to people outside it, for example to a guest who
 * scanned the facility's QR code: its public name and location, and whether it is open for
 * registration. Contains nothing about the business, staff, licences or guests.
 */
public interface FacilityDirectory {

    Optional<PublicFacility> publicInfo(UUID facilityId);

    /**
     * Registry facts of the facilities {@code principal} may see under the registry access policy
     * (hotel: assigned facilities; RNP: jurisdiction; RRA and platform: all). No guest data.
     */
    List<RegistryFacility> visibleTo(RagisPrincipal principal);

    /** Registry facts of one facility, if {@code principal} may see it. */
    Optional<RegistryFacility> visible(RagisPrincipal principal, UUID facilityId);

    record RegistryFacility(UUID id, String facilityCode, String name, UUID businessId, String businessTin,
                            String businessName, String categoryCode,
                            String districtCode, String districtName, String provinceName, String status,
                            int declaredRoomCount, int declaredBedCapacity, java.time.Instant activeSince) {
        /** @param activeSince start of the current ACTIVE period, or null when the facility is not active */
    }

    /** @param operational true when the facility is ACTIVE and may register guests */
    record PublicFacility(UUID id, String facilityCode, String name, String districtName, boolean operational) {
    }
}
