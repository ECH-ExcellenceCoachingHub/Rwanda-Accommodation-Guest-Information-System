package rw.ragis.reporting.internal.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyReportRevisionRepository extends JpaRepository<DailyReportRevision, UUID> {

    List<DailyReportRevision> findByReportIdOrderByRevisionAsc(UUID reportId);

    Optional<DailyReportRevision> findByReportIdAndRevision(UUID reportId, int revision);

    List<DailyReportRevision> findByReportIdIn(Collection<UUID> reportIds);
}
