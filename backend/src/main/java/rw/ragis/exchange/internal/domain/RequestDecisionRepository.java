package rw.ragis.exchange.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestDecisionRepository extends JpaRepository<RequestDecision, UUID> {

    List<RequestDecision> findByRequestIdOrderByDecidedAtAsc(UUID requestId);
}
