package rw.ragis.accommodation.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacilityStatusChangeRepository extends JpaRepository<FacilityStatusChange, UUID> {

    List<FacilityStatusChange> findByFacilityIdOrderByChangedAtAsc(UUID facilityId);

    List<FacilityStatusChange> findByFacilityIdInAndToStatus(java.util.Collection<UUID> facilityIds, FacilityStatus toStatus);
}
