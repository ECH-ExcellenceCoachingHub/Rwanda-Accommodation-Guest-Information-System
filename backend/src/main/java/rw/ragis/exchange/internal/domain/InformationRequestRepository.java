package rw.ragis.exchange.internal.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InformationRequestRepository extends JpaRepository<InformationRequest, UUID> {

    Page<InformationRequest> findByRequesterSubject(String requesterSubject, Pageable pageable);

    List<InformationRequest> findByStatusAndCategoryInOrderBySubmittedAtAsc(InformationRequest.Status status,
                                                                            Collection<RequestCategory> categories);

    boolean existsByReference(String reference);
}
