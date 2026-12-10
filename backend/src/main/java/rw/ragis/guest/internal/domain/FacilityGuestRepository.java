package rw.ragis.guest.internal.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacilityGuestRepository extends JpaRepository<FacilityGuest, UUID> {

    Optional<FacilityGuest> findByFacilityIdAndGuestId(UUID facilityId, UUID guestId);
}
