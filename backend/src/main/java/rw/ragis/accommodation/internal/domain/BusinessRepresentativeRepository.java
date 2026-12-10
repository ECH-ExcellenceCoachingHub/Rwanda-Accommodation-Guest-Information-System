package rw.ragis.accommodation.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessRepresentativeRepository extends JpaRepository<BusinessRepresentative, UUID> {

    boolean existsByBusinessIdAndUserSubjectAndActiveTrue(UUID businessId, String userSubject);

    List<BusinessRepresentative> findByUserSubjectAndActiveTrue(String userSubject);
}
