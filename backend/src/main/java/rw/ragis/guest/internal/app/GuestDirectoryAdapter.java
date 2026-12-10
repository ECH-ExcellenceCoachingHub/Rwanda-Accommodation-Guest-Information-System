package rw.ragis.guest.internal.app;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.guest.GuestDirectory;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.shared.crypto.PersonalDataProtector;
import rw.ragis.guest.internal.domain.FacilityGuestRepository;
import rw.ragis.guest.internal.domain.Guest;
import rw.ragis.guest.internal.domain.GuestRepository;

@Component
class GuestDirectoryAdapter implements GuestDirectory {

    private final GuestRepository guests;
    private final FacilityGuestRepository links;
    private final JdbcClient jdbc;
    private final PersonalDataProtector protector;

    GuestDirectoryAdapter(GuestRepository guests, FacilityGuestRepository links, JdbcClient jdbc,
                          PersonalDataProtector protector) {
        this.guests = guests;
        this.links = links;
        this.jdbc = jdbc;
        this.protector = protector;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GuestRef> findByDocument(IdentityDocumentType type, String issuingCountry, String documentNumber) {
        String number = IdentityDocuments.normalizeNumber(documentNumber);
        String index = protector.blindIndex("guest-document", IdentityDocuments.indexInput(type, issuingCountry, number));
        return guests.findByDocumentBlindIndex(index).map(GuestDirectoryAdapter::ref);
    }

    @Override
    public String normalizeDocumentNumber(String documentNumber) {
        return IdentityDocuments.normalizeNumber(documentNumber);
    }

    @Override
    public String documentFormatProblem(IdentityDocumentType type, String issuingCountry, String normalizedNumber) {
        return IdentityDocuments.formatProblem(type, issuingCountry, normalizedNumber);
    }

    @Override
    @Transactional(readOnly = true)
    public long newRegistrations(UUID facilityId, Instant from, Instant to) {
        return jdbc.sql("""
                SELECT count(*) FROM identity.facility_guests
                 WHERE facility_id = :f AND first_linked_at >= :from AND first_linked_at < :to""")
                .param("f", facilityId).param("from", from.atOffset(ZoneOffset.UTC)).param("to", to.atOffset(ZoneOffset.UTC))
                .query(Long.class).single();
    }

    @Override
    @Transactional(readOnly = true)
    public long unverifiedAmong(Collection<UUID> guestIds) {
        if (guestIds.isEmpty()) {
            return 0;
        }
        return jdbc.sql("SELECT count(*) FROM identity.guests WHERE id IN (:ids) AND verification_status <> 'VERIFIED'")
                .param("ids", guestIds.stream().distinct().toList()).query(Long.class).single();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GuestRef> registeredAt(UUID facilityId, UUID guestId) {
        if (links.findByFacilityIdAndGuestId(facilityId, guestId).isEmpty()) {
            return Optional.empty();
        }
        return guests.findById(guestId).map(GuestDirectoryAdapter::ref);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, GuestRef> refs(Collection<UUID> guestIds) {
        if (guestIds.isEmpty()) {
            return Map.of();
        }
        return guests.findAllById(guestIds).stream().map(GuestDirectoryAdapter::ref)
                .collect(Collectors.toUnmodifiableMap(GuestRef::id, Function.identity()));
    }

    private static GuestRef ref(Guest g) {
        String name = g.getGivenNames() == null || g.getGivenNames().isBlank()
                ? g.getSurname() : g.getSurname() + ", " + g.getGivenNames();
        return new GuestRef(g.getId(), name, g.getDocumentType().name(), g.getIssuingCountry(),
                "••••" + g.getDocumentNumberLast4(), g.getNationality(), g.getVerificationStatus().name());
    }
}
