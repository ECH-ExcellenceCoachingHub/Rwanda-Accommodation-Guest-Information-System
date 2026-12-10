package rw.ragis.guest.internal.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuestRepository extends JpaRepository<Guest, UUID> {

    Optional<Guest> findByDocumentBlindIndex(String documentBlindIndex);

    /** Guests registered at a facility, optionally filtered by a name fragment (lower case). */
    @Query(value = """
            SELECT g FROM Guest g, FacilityGuest fg
            WHERE fg.guestId = g.id AND fg.facilityId = :facilityId
              AND (:name IS NULL OR lower(g.surname) LIKE :name OR lower(g.givenNames) LIKE :name)
            ORDER BY fg.lastLinkedAt DESC
            """,
            countQuery = """
            SELECT count(g) FROM Guest g, FacilityGuest fg
            WHERE fg.guestId = g.id AND fg.facilityId = :facilityId
              AND (:name IS NULL OR lower(g.surname) LIKE :name OR lower(g.givenNames) LIKE :name)
            """)
    Page<Guest> findAtFacility(@Param("facilityId") UUID facilityId, @Param("name") String namePattern,
                               Pageable pageable);
}
