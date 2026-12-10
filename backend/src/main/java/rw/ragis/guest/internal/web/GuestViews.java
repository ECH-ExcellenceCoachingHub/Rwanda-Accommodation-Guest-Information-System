package rw.ragis.guest.internal.web;

import java.util.UUID;
import org.springframework.stereotype.Component;
import rw.ragis.guest.internal.app.Countries;
import rw.ragis.guest.internal.app.GuestService;
import rw.ragis.guest.internal.app.GuestService.Contact;
import rw.ragis.guest.internal.app.GuestService.Registration;
import rw.ragis.guest.internal.domain.FacilityGuest;
import rw.ragis.guest.internal.domain.Guest;
import rw.ragis.guest.internal.domain.IdentityVerificationRecord;
import rw.ragis.guest.internal.domain.VerificationStatus;
import rw.ragis.guest.internal.web.GuestDtos.GuestRegistrationResponse;
import rw.ragis.guest.internal.web.GuestDtos.GuestSummary;
import rw.ragis.guest.internal.web.GuestDtos.GuestView;
import rw.ragis.guest.internal.web.GuestDtos.VerificationAttemptView;
import rw.ragis.guest.internal.web.GuestDtos.VerificationRecordView;
import rw.ragis.guest.internal.web.GuestDtos.VerificationView;
import rw.ragis.integration.IdentityVerificationResult;

/** Maps guest records to API views. Document numbers are only ever shown masked. */
@Component
class GuestViews {

    private final GuestService guests;
    private final Countries countries;

    GuestViews(GuestService guests, Countries countries) {
        this.guests = guests;
        this.countries = countries;
    }

    GuestView guest(UUID facilityId, Guest g) {
        Contact contact = guests.contactOf(g);
        FacilityGuest link = guests.link(facilityId, g.getId());
        return new GuestView(g.getId(), g.getVersion(), g.getDocumentType(), g.getIssuingCountry(),
                countries.name(g.getIssuingCountry()).orElse(g.getIssuingCountry()), mask(g.getDocumentNumberLast4()),
                g.getGivenNames(), g.getSurname(), g.getDateOfBirth(), g.getSex(), g.getNationality(),
                countries.name(g.getNationality()).orElse(g.getNationality()), contact.phone(), contact.email(),
                verification(g), link.getFirstLinkedAt(), link.getLastLinkedAt(), g.getCreatedAt());
    }

    GuestSummary summary(Guest g) {
        return new GuestSummary(g.getId(), g.getDocumentType(), g.getIssuingCountry(), mask(g.getDocumentNumberLast4()),
                g.getGivenNames(), g.getSurname(), g.getDateOfBirth(), g.getNationality(), g.getVerificationStatus(),
                isSynthetic(g.getVerificationSource()));
    }

    GuestRegistrationResponse registration(UUID facilityId, Registration r, String outcome) {
        IdentityVerificationResult v = r.verification();
        VerificationAttemptView attempt = v == null ? null : new VerificationAttemptView(v.outcome(), v.provider(),
                v.source(), v.synthetic(), attemptNotice(v));
        return new GuestRegistrationResponse(outcome, guest(facilityId, r.guest()), attempt);
    }

    VerificationRecordView verificationRecord(IdentityVerificationRecord r) {
        return new VerificationRecordView(r.getId(), r.getProvider(), r.getOutcome(), r.getSource(),
                isSynthetic(r.getSource()), r.getRequestedAt());
    }

    private static VerificationView verification(Guest g) {
        boolean synthetic = isSynthetic(g.getVerificationSource());
        String notice = switch (g.getVerificationStatus()) {
            case VERIFIED -> synthetic
                    ? "Matched the SYNTHETIC development dataset. This is not an official identity verification."
                    : "Details confirmed by the national identity service.";
            case UNVERIFIED -> "Recorded from the document presented. Not confirmed by an identity service.";
            case MISMATCH -> "The identity service holds different details for this document. "
                    + "Check the document and correct any typing errors.";
            case NOT_FOUND -> "The identity service has no record of this document. Check the document number.";
        };
        return new VerificationView(g.getVerificationStatus(),
                g.getVerificationStatus() == VerificationStatus.UNVERIFIED ? null : g.getVerificationSource(),
                synthetic, g.getVerifiedAt(), notice);
    }

    private static String attemptNotice(IdentityVerificationResult v) {
        return switch (v.outcome()) {
            case VERIFIED -> v.synthetic() ? "Matched the SYNTHETIC development dataset (not an official verification)."
                    : "Identity confirmed.";
            case MISMATCH -> "The details do not match the identity service's record for this document.";
            case NOT_FOUND -> "The identity service has no record of this document.";
            case UNAVAILABLE -> "The identity service is unavailable. The guest is registered as unverified; "
                    + "try the verification again later.";
            case NOT_SUPPORTED -> "No identity service is available for this document type. "
                    + "The guest is registered as unverified.";
        };
    }

    static String mask(String last4) {
        return "••••" + last4;
    }

    static boolean isSynthetic(String source) {
        return source != null && source.startsWith("MOCK_");
    }
}
