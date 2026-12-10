package rw.ragis.integration;

/**
 * Port to the RRA taxpayer registry (TIN lookup). Results carry their {@code source} so that the
 * UI and audit trail always show whether data came from an authorized live service or from the
 * synthetic development dataset.
 *
 * <p>A FOUND result only confirms the taxpayer record; it is <strong>not</strong> evidence that an
 * accommodation facility is licensed.
 */
public interface TaxpayerRegistry {

    /** @param tin a 9-digit Rwandan TIN (callers validate format first) */
    TaxpayerLookupResult lookup(String tin);
}
