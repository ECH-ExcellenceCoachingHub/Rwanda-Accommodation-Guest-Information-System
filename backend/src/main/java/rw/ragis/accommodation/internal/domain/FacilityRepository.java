package rw.ragis.accommodation.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface FacilityRepository extends JpaRepository<Facility, UUID>, JpaSpecificationExecutor<Facility> {

    @Query(value = "SELECT nextval('accommodation.facility_code_seq')", nativeQuery = true)
    long nextFacilityNumber();

    List<Facility> findByBusinessId(UUID businessId);
}
