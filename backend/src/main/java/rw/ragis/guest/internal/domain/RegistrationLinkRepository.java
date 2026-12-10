package rw.ragis.guest.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationLinkRepository extends JpaRepository<RegistrationLink, UUID> {

    Optional<RegistrationLink> findByFacilityIdAndStatus(UUID facilityId, RegistrationLink.Status status);

    List<RegistrationLink> findTop10ByFacilityIdOrderByCreatedAtDesc(UUID facilityId);
}
