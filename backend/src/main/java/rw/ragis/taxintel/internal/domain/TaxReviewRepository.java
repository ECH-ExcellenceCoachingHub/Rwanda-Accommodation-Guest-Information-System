package rw.ragis.taxintel.internal.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaxReviewRepository extends JpaRepository<TaxReview, UUID> {

    List<TaxReview> findByStatusInOrderByOpenedAtDesc(Collection<TaxReview.Status> statuses);

    List<TaxReview> findByPeriodAndStatusNot(String period, TaxReview.Status status);

    List<TaxReview> findByBusinessIdOrderByOpenedAtDesc(UUID businessId);

    boolean existsByReference(String reference);
}
