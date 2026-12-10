package rw.ragis.taxintel.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewNoteRepository extends JpaRepository<ReviewNote, UUID> {

    List<ReviewNote> findByReviewIdOrderByCreatedAtAsc(UUID reviewId);
}
