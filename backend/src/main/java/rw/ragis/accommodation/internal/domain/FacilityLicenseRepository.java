package rw.ragis.accommodation.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacilityLicenseRepository extends JpaRepository<FacilityLicense, UUID> {

    List<FacilityLicense> findByFacilityIdOrderBySubmittedAtDesc(UUID facilityId);

    Optional<FacilityLicense> findByIdAndFacilityId(UUID id, UUID facilityId);

    boolean existsByFacilityIdAndIssuingAuthorityAndLicenseNumber(UUID facilityId, String issuingAuthority,
                                                                   String licenseNumber);
}
