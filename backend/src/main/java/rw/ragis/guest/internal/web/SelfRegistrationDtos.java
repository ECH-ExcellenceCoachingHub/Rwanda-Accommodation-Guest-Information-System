package rw.ragis.guest.internal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import rw.ragis.guest.internal.app.SelfRegistrationService.Submission;
import rw.ragis.guest.internal.domain.SelfRegistration;
import rw.ragis.guest.internal.domain.Sex;
import rw.ragis.integration.IdentityDocumentType;

/** Contracts of QR self-registration: the public guest flow and the reception queue. */
final class SelfRegistrationDtos {

    private SelfRegistrationDtos() {
    }

    // ---- Public ---------------------------------------------------------------------------------

    record OpenSessionRequest(@NotBlank @Size(max = 80) String token) {
    }

    record PublicFacilityView(String name, String facilityCode, String districtName) {
    }

    record SessionView(UUID sessionId, String secret, Instant expiresAt, PublicFacilityView facility,
                       String consentVersion) {
    }

    record DetailsRequest(@NotNull IdentityDocumentType documentType,
                          @NotBlank @Size(min = 3, max = 3) String issuingCountry,
                          @NotBlank @Size(max = 40) String documentNumber,
                          @Size(max = 150) String givenNames,
                          @NotBlank @Size(max = 150) String surname,
                          @NotNull LocalDate dateOfBirth,
                          @NotNull Sex sex,
                          @NotBlank @Size(min = 3, max = 3) String nationality,
                          @Size(max = 24) @Pattern(regexp = "^[+0-9 ()-]*$", message = "may contain digits, spaces and + ( ) -")
                          String phone,
                          @Size(max = 254) @Pattern(regexp = "^$|^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "must be an email address")
                          String email) {

        Submission toSubmission() {
            return new Submission(documentType, issuingCountry, documentNumber, givenNames, surname, dateOfBirth, sex,
                    nationality, phone, email);
        }

        @Override
        public String toString() {
            return "DetailsRequest[" + documentType + ", " + issuingCountry + "]";
        }
    }

    record SubmitRequest(@NotBlank @Size(max = 100) String secret, @NotBlank @Size(max = 32) String consentVersion,
                         @NotNull @Valid DetailsRequest details) {
    }

    record StatusRequest(@NotBlank @Size(max = 16) String reference, @NotBlank @Size(max = 100) String secret) {
    }

    record ReceiptView(String reference, SelfRegistration.Status status, Instant expiresAt, String facilityName) {
    }

    // ---- Reception ------------------------------------------------------------------------------

    record RegistrationLinkView(UUID id, String token, Instant createdAt) {
    }

    record LinkHistoryView(UUID id, String status, Instant createdAt, Instant revokedAt, String revokeReason) {
    }

    record RevokeLinkRequest(@NotBlank @Size(min = 5, max = 300) String reason) {
    }

    /** Pending items carry the submitted details; closed ones only their outcome. */
    record QueueItemView(UUID id, Long version, String reference, SelfRegistration.Status status,
                         IdentityDocumentType documentType, Instant submittedAt, Instant expiresAt, Instant decidedAt,
                         String decisionReason, UUID guestId, SubmissionView details) {
    }

    record SubmissionView(IdentityDocumentType documentType, String issuingCountry, String documentNumber,
                          String givenNames, String surname, LocalDate dateOfBirth, Sex sex, String nationality,
                          String phone, String email) {
    }

    record AcceptRequest(@NotNull Long version, @NotNull @Valid DetailsRequest details) {
    }

    record RejectRequest(@NotNull Long version, @NotBlank @Size(min = 5, max = 300) String reason) {
    }

    record AcceptedView(UUID guestId, boolean guestCreated, String verificationOutcome) {
    }

    record PendingCountView(long pending) {
    }
}
