package rw.ragis.guest.internal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import rw.ragis.guest.internal.app.GuestService.Contact;
import rw.ragis.guest.internal.app.GuestService.GuestIdentity;
import rw.ragis.guest.internal.domain.Sex;
import rw.ragis.guest.internal.domain.VerificationStatus;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.integration.IdentityVerificationResult;

/** Request and response contracts of the guest identity API. */
final class GuestDtos {

    static final String COUNTRY_PATTERN = "^[A-Z]{3}$";
    static final String PHONE_PATTERN = "^\\+?[0-9][0-9 ()-]{6,19}$";

    private GuestDtos() {
    }

    // ---- Requests ------------------------------------------------------------------------------

    record IdentityRequest(
            @NotNull IdentityDocumentType documentType,
            @NotBlank @Pattern(regexp = COUNTRY_PATTERN, message = "must be an ISO 3166 alpha-3 code") String issuingCountry,
            @NotBlank @Size(max = 40) String documentNumber,
            @Size(max = 150) String givenNames,
            @NotBlank @Size(max = 150) String surname,
            @NotNull LocalDate dateOfBirth,
            @NotNull Sex sex,
            @NotBlank @Pattern(regexp = COUNTRY_PATTERN, message = "must be an ISO 3166 alpha-3 code") String nationality) {

        GuestIdentity toIdentity() {
            return new GuestIdentity(documentType, issuingCountry, documentNumber, givenNames == null ? "" : givenNames,
                    surname, dateOfBirth, sex, nationality);
        }

        @Override
        public String toString() {
            return "IdentityRequest[" + documentType + ", " + issuingCountry + "]";
        }
    }

    record ContactRequest(
            @Pattern(regexp = PHONE_PATTERN, message = "must be a valid phone number") String phone,
            @Email @Size(max = 254) String email) {

        Contact toContact() {
            return new Contact(phone, email);
        }

        @Override
        public String toString() {
            return "ContactRequest[redacted]";
        }
    }

    record RegisterGuestRequest(@NotNull @Valid IdentityRequest identity, @Valid ContactRequest contact) {
    }

    record UpdateContactRequest(@NotNull Long version, @NotNull @Valid ContactRequest contact) {
    }

    /** Correction of an unverified record; the document fields of {@code identity} are ignored. */
    record CorrectIdentityRequest(@NotNull Long version, @NotBlank @Size(max = 150) String surname,
                                  @Size(max = 150) String givenNames, @NotNull LocalDate dateOfBirth,
                                  @NotNull Sex sex,
                                  @NotBlank @Pattern(regexp = COUNTRY_PATTERN, message = "must be an ISO 3166 alpha-3 code")
                                  String nationality) {

        GuestIdentity toIdentity() {
            return new GuestIdentity(null, null, null, givenNames == null ? "" : givenNames, surname, dateOfBirth, sex,
                    nationality);
        }
    }

    // ---- Responses -----------------------------------------------------------------------------

    /**
     * @param documentNumberMasked only the last four characters are ever returned
     * @param verification         current state; {@code syntheticData} is true when the deciding
     *                             result came from a development mock, never from an official service
     */
    record GuestView(UUID id, Long version, IdentityDocumentType documentType, String issuingCountry,
                     String issuingCountryName, String documentNumberMasked, String givenNames, String surname,
                     LocalDate dateOfBirth, Sex sex, String nationality, String nationalityName, String phone,
                     String email, VerificationView verification, Instant firstRegisteredHereAt,
                     Instant lastRegisteredHereAt, Instant createdAt) {
    }

    record VerificationView(VerificationStatus status, String source, boolean syntheticData, Instant verifiedAt,
                            String notice) {
    }

    /** Compact row for lists. */
    record GuestSummary(UUID id, IdentityDocumentType documentType, String issuingCountry, String documentNumberMasked,
                        String givenNames, String surname, LocalDate dateOfBirth, String nationality,
                        VerificationStatus verificationStatus, boolean syntheticVerification) {
    }

    /**
     * @param outcome      CREATED (new record), LINKED_EXISTING (known document, details matched) or
     *                     UPDATED (correction / re-verification)
     * @param attempt      result of the verification attempted by this request, if any
     */
    record GuestRegistrationResponse(String outcome, GuestView guest, VerificationAttemptView attempt) {
    }

    record VerificationAttemptView(IdentityVerificationResult.Outcome outcome, String provider, String source,
                                   boolean syntheticData, String notice) {
    }

    record VerificationRecordView(UUID id, String provider, IdentityVerificationResult.Outcome outcome, String source,
                                  boolean syntheticData, Instant requestedAt) {
    }

    record WorkplaceView(UUID facilityId, String facilityCode, String name, String status, boolean operational,
                         boolean manager, int declaredRoomCount) {
    }

    record CountryView(String code, String name) {
    }
}
