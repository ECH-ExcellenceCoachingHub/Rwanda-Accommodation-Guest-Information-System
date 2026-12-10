package rw.ragis.integration;

import java.time.LocalDate;

/**
 * @param status outcome of the lookup
 * @param record taxpayer data when {@code status == FOUND}, otherwise null
 * @param source data provenance, e.g. {@code MOCK_RRA_SYNTHETIC} - never omitted
 */
public record TaxpayerLookupResult(Status status, TaxpayerRecord record, String source) {

    public enum Status { FOUND, NOT_FOUND, UNAVAILABLE }

    public record TaxpayerRecord(String tin, String legalName, String tradingName, String taxpayerStatus,
                                 LocalDate registeredOn) {
    }

    public static TaxpayerLookupResult unavailable(String source) {
        return new TaxpayerLookupResult(Status.UNAVAILABLE, null, source);
    }
}
