package rw.ragis.integration.internal;

import rw.ragis.integration.IdentityVerificationRequest;
import rw.ragis.integration.IdentityVerificationResult;
import rw.ragis.integration.IdentityVerificationResult.Outcome;
import rw.ragis.integration.IdentityVerifier;

/**
 * Records every call in {@code integration.integration_logs} (subject only as a hash of the opaque
 * blind-index reference); upstream failures become UNAVAILABLE so registration can continue.
 */
class LoggingIdentityVerifier implements IdentityVerifier {

    private final IdentityVerifier delegate;
    private final IntegrationLog log;
    private final String provider;
    private final String mode;

    LoggingIdentityVerifier(IdentityVerifier delegate, IntegrationLog log, String provider, String mode) {
        this.delegate = delegate;
        this.log = log;
        this.provider = provider;
        this.mode = mode;
    }

    @Override
    public IdentityVerificationResult verify(IdentityVerificationRequest request) {
        long start = System.nanoTime();
        IdentityVerificationResult result;
        String error = null;
        try {
            result = delegate.verify(request);
        } catch (RuntimeException e) {
            error = e.getClass().getSimpleName();
            result = new IdentityVerificationResult(Outcome.UNAVAILABLE, provider, provider + "_ERROR");
        }
        log.record(provider, mode, "IDENTITY_VERIFICATION", result.outcome().name(),
                (System.nanoTime() - start) / 1_000_000, request.subjectReference(), error);
        return result;
    }
}
