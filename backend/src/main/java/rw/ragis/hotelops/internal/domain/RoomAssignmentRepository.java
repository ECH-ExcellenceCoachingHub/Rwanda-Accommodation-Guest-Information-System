package rw.ragis.hotelops.internal.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomAssignmentRepository extends JpaRepository<RoomAssignment, UUID> {

    /** Current (open, not voided) assignment of a stay. */
    @Query("SELECT a FROM RoomAssignment a WHERE a.stayId = :stayId AND a.endedAt IS NULL AND a.voided = false")
    Optional<RoomAssignment> findOpen(@Param("stayId") UUID stayId);

    @Query("SELECT a FROM RoomAssignment a WHERE a.stayId IN :stayIds AND a.endedAt IS NULL AND a.voided = false")
    List<RoomAssignment> findOpen(@Param("stayIds") Collection<UUID> stayIds);

    /** Guests currently in a room. */
    @Query("SELECT count(a) FROM RoomAssignment a WHERE a.roomId = :roomId AND a.endedAt IS NULL AND a.voided = false")
    long countOccupants(@Param("roomId") UUID roomId);

    @Query("""
            SELECT a.roomId, count(a) FROM RoomAssignment a, Room r
            WHERE r.id = a.roomId AND r.facilityId = :facilityId AND a.endedAt IS NULL AND a.voided = false
            GROUP BY a.roomId""")
    List<Object[]> occupantsByRoom(@Param("facilityId") UUID facilityId);

    List<RoomAssignment> findByStayIdOrderByStartedAt(UUID stayId);
}
