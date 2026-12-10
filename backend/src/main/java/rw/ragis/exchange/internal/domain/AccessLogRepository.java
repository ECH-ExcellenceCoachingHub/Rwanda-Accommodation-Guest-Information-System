package rw.ragis.exchange.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccessLogRepository extends JpaRepository<AccessLogEntry, UUID> {

    List<AccessLogEntry> findByRequestIdOrderByAccessedAtDesc(UUID requestId);
}
