package rw.ragis.hotelops.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomCategoryRepository extends JpaRepository<RoomCategory, UUID> {

    List<RoomCategory> findByFacilityIdOrderByName(UUID facilityId);

    Optional<RoomCategory> findByIdAndFacilityId(UUID id, UUID facilityId);

    boolean existsByFacilityIdAndNameIgnoreCase(UUID facilityId, String name);

    boolean existsByFacilityIdAndNameIgnoreCaseAndIdNot(UUID facilityId, String name, UUID id);
}
