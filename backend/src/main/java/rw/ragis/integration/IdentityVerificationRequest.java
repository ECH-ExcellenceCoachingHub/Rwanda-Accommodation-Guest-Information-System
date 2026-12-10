package rw.ragis.integration;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Details presented by a guest. {@code documentNumber} is normalized (upper case, no spaces or
 * separators). {@code subjectReference} is an opaque, non-reversible reference (a keyed blind
 * index) used for correlating integration logs; it must never be the document number itself.
 */
public record IdentityVerificationRequest(IdentityDocumentType documentType, String issuingCountry,
                                          String documentNumber, String givenNames, String surname,
                                          LocalDate dateOfBirth, String subjectReference) {

    public IdentityVerificationRequest {
        Objects.requireNonNull(documentType, "documentType");
        Objects.requireNonNull(issuingCountry, "issuingCountry");
        Objects.requireNonNull(documentNumber, "documentNumber");
        Objects.requireNonNull(subjectReference, "subjectReference");
    }

    @Override
    public String toString() {
        // Never print personal data (records' default toString would include every field).
        return "IdentityVerificationRequest[" + documentType + ", " + issuingCountry + "]";
    }
}
