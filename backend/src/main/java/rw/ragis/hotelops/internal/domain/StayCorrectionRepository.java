package rw.ragis.hotelops.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StayCorrectionRepository extends JpaRepository<StayCorrection, UUID> {

    List<StayCorrection> findByStayIdOrderByCorrectedAt(UUID stayId);
}
