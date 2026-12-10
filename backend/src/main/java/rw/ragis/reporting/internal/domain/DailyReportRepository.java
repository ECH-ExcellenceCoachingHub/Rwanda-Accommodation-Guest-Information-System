package rw.ragis.reporting.internal.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyReportRepository extends JpaRepository<DailyReport, UUID> {

    Optional<DailyReport> findByFacilityIdAndReportDate(UUID facilityId, LocalDate reportDate);

    List<DailyReport> findByFacilityIdAndReportDateBetweenOrderByReportDateDesc(UUID facilityId, LocalDate from, LocalDate to);

    List<DailyReport> findByFacilityIdInAndReportDateBetween(Collection<UUID> facilityIds, LocalDate from, LocalDate to);
}
