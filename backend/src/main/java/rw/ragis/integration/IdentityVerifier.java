package rw.ragis.integration;

/**
 * Port to the national identity services: NIDA for Rwandan national ID cards, DGIE for passports
 * and residence permits. The verifier only answers whether the presented details match the
 * authoritative record; it never returns the record itself (data minimisation).
 *
 * <p>Every result carries its {@code source}. A result from a synthetic mock must never be
 * presented as an official verification.
 */
public interface IdentityVerifier {

    IdentityVerificationResult verify(IdentityVerificationRequest request);
}
