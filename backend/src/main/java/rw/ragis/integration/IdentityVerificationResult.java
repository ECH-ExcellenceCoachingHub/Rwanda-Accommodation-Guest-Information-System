package rw.ragis.integration;

/**
 * @param outcome  whether the presented details match the authoritative record
 * @param provider which service was asked: {@code NIDA}, {@code DGIE} or {@code NONE}
 * @param source   data provenance, e.g. {@code MOCK_NIDA_SYNTHETIC} - never omitted
 */
public record IdentityVerificationResult(Outcome outcome, String provider, String source) {

    public enum Outcome {
        /** Details match the authoritative record. */
        VERIFIED,
        /** The document exists but the presented details differ. */
        MISMATCH,
        /** The provider has no record of this document. */
        NOT_FOUND,
        /** The provider could not be reached or is disabled; registration continues unverified. */
        UNAVAILABLE,
        /** No verification service exists for this document type / issuing country. */
        NOT_SUPPORTED
    }

    public boolean synthetic() {
        return source != null && source.startsWith("MOCK_");
    }
}
