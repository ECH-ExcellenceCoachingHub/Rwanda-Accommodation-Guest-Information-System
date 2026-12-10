package rw.ragis.guest.internal.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdentityVerificationRecordRepository extends JpaRepository<IdentityVerificationRecord, UUID> {

    List<IdentityVerificationRecord> findByGuestIdOrderByRequestedAtDesc(UUID guestId);
}
