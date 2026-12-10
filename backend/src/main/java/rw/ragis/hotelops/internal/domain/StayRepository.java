package rw.ragis.hotelops.internal.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StayRepository extends JpaRepository<Stay, UUID> {

    Optional<Stay> findByIdAndFacilityId(UUID id, UUID facilityId);

    Page<Stay> findByFacilityIdAndStatus(UUID facilityId, StayStatus status, Pageable pageable);

    Page<Stay> findByFacilityId(UUID facilityId, Pageable pageable);

    Page<Stay> findByFacilityIdAndGuestId(UUID facilityId, UUID guestId, Pageable pageable);

    boolean existsByFacilityIdAndGuestIdAndStatus(UUID facilityId, UUID guestId, StayStatus status);

    long countByFacilityIdAndStatus(UUID facilityId, StayStatus status);
}
