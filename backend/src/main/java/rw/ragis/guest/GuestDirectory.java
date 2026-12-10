package rw.ragis.guest;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Public API of the guest module for modules that operate on registered guests (stays, reporting).
 * Callers must already have authorized the user for the facility; this API only answers whether a
 * guest is registered there and returns a minimal, masked reference - never document numbers or
 * contact details.
 */
public interface GuestDirectory {

    /** The guest, if registered at {@code facilityId}. */
    Optional<GuestRef> registeredAt(UUID facilityId, UUID guestId);

    /** References for display, keyed by guest id (unknown ids are omitted). */
    Map<UUID, GuestRef> refs(Collection<UUID> guestIds);

    /**
     * The guest holding this identity document, wherever registered. For approved institutional
     * information requests only; the caller must have authorised the lookup and logs it.
     */
    Optional<GuestRef> findByDocument(rw.ragis.integration.IdentityDocumentType type, String issuingCountry,
                                      String documentNumber);

    /** The document number in canonical form (spaces and dashes removed, upper case). */
    String normalizeDocumentNumber(String documentNumber);

    /** Why the number is not valid for this document type and country, or null when it is. */
    String documentFormatProblem(rw.ragis.integration.IdentityDocumentType type, String issuingCountry,
                                 String normalizedNumber);

    /** Guests registered at the facility for the first time within [from, to). */
    long newRegistrations(UUID facilityId, java.time.Instant from, java.time.Instant to);

    /** How many of these guests are not (yet) confirmed by an identity service. */
    long unverifiedAmong(Collection<UUID> guestIds);

    /**
     * @param displayName          "SURNAME, Given names"
     * @param documentNumberMasked last four characters only
     * @param verificationStatus   UNVERIFIED, VERIFIED, MISMATCH or NOT_FOUND
     */
    record GuestRef(UUID id, String displayName, String documentType, String issuingCountry,
                    String documentNumberMasked, String nationality, String verificationStatus) {
    }
}
