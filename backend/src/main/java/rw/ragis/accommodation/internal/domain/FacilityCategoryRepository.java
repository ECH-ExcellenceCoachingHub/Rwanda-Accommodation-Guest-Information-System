package rw.ragis.accommodation.internal.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacilityCategoryRepository extends JpaRepository<FacilityCategory, String> {

    List<FacilityCategory> findByActiveTrueOrderByDisplayOrder();
}
