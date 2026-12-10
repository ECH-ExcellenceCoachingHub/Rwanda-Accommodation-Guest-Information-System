package rw.ragis.hotelops.internal.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomRepository extends JpaRepository<Room, UUID> {

    List<Room> findByFacilityIdOrderByRoomNumber(UUID facilityId);

    Optional<Room> findByIdAndFacilityId(UUID id, UUID facilityId);

    /** Serialises check-ins into the same room so the capacity check cannot race. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Room r WHERE r.id = :id AND r.facilityId = :facilityId")
    Optional<Room> lockByIdAndFacilityId(@Param("id") UUID id, @Param("facilityId") UUID facilityId);

    boolean existsByFacilityIdAndRoomNumberIgnoreCase(UUID facilityId, String roomNumber);

    long countByFacilityIdAndStatusNot(UUID facilityId, RoomStatus status);
}
