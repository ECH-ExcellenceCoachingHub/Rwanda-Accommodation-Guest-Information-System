package rw.ragis.guest.internal.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SelfRegistrationRepository extends JpaRepository<SelfRegistration, UUID> {

    Optional<SelfRegistration> findByReference(String reference);

    Optional<SelfRegistration> findByIdAndFacilityId(UUID id, UUID facilityId);

    Page<SelfRegistration> findByFacilityIdAndStatus(UUID facilityId, SelfRegistration.Status status, Pageable pageable);

    long countByFacilityIdAndStatus(UUID facilityId, SelfRegistration.Status status);

    List<SelfRegistration> findTop200ByStatusAndExpiresAtBefore(SelfRegistration.Status status, Instant now);
}
