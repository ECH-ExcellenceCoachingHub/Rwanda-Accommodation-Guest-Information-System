package rw.ragis.accommodation.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacilityStaffRepository extends JpaRepository<FacilityStaff, UUID> {

    List<FacilityStaff> findByUserSubjectAndActiveTrue(String userSubject);

    Optional<FacilityStaff> findByFacilityIdAndUserSubjectAndActiveTrue(UUID facilityId, String userSubject);

    List<FacilityStaff> findByFacilityIdOrderByGrantedAtDesc(UUID facilityId);

    Optional<FacilityStaff> findByIdAndFacilityId(UUID id, UUID facilityId);

    long countByFacilityIdAndFacilityRoleAndActiveTrue(UUID facilityId, FacilityRole role);
}
