package rw.ragis.integration.internal;

import rw.ragis.integration.TaxpayerLookupResult;
import rw.ragis.integration.TaxpayerRegistry;

/** Records every lookup in {@code integration.integration_logs}; upstream failures become UNAVAILABLE. */
class LoggingTaxpayerRegistry implements TaxpayerRegistry {

    private final TaxpayerRegistry delegate;
    private final IntegrationLog log;
    private final String mode;

    LoggingTaxpayerRegistry(TaxpayerRegistry delegate, IntegrationLog log, String mode) {
        this.delegate = delegate;
        this.log = log;
        this.mode = mode;
    }

    @Override
    public TaxpayerLookupResult lookup(String tin) {
        long start = System.nanoTime();
        TaxpayerLookupResult result;
        String error = null;
        try {
            result = delegate.lookup(tin);
        } catch (RuntimeException e) {
            error = e.getClass().getSimpleName();
            result = TaxpayerLookupResult.unavailable("RRA_TAXPAYER_REGISTRY");
        }
        log.record("RRA_TAXPAYER_REGISTRY", mode, "TAXPAYER_LOOKUP", result.status().name(),
                (System.nanoTime() - start) / 1_000_000, tin, error);
        return result;
    }
}
