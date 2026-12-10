package rw.ragis.integration.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import rw.ragis.integration.TaxpayerLookupResult;
import rw.ragis.integration.TaxpayerLookupResult.TaxpayerRecord;
import rw.ragis.integration.TaxpayerRegistry;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Development/test adapter backed by {@code mock/rra-taxpayers-synthetic.json}. Every record is
 * fictional and every result is labelled {@code MOCK_RRA_SYNTHETIC}. TIN {@code 999999999}
 * simulates an unavailable upstream service.
 */
class MockTaxpayerRegistry implements TaxpayerRegistry {

    static final String UNAVAILABLE_TIN = "999999999";

    private final Map<String, TaxpayerRecord> records;

    MockTaxpayerRegistry(JsonMapper json) {
        try (InputStream in = getClass().getResourceAsStream("/mock/rra-taxpayers-synthetic.json")) {
            if (in == null) {
                throw new IllegalStateException("Synthetic taxpayer dataset missing from classpath");
            }
            List<TaxpayerRecord> list = json.readValue(in, new TypeReference<List<TaxpayerRecord>>() {
            });
            this.records = list.stream().collect(Collectors.toUnmodifiableMap(TaxpayerRecord::tin, Function.identity()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public TaxpayerLookupResult lookup(String tin) {
        if (UNAVAILABLE_TIN.equals(tin)) {
            return TaxpayerLookupResult.unavailable(TaxpayerRegistryConfiguration.MOCK_SOURCE);
        }
        TaxpayerRecord record = records.get(tin);
        return record == null
                ? new TaxpayerLookupResult(TaxpayerLookupResult.Status.NOT_FOUND, null, TaxpayerRegistryConfiguration.MOCK_SOURCE)
                : new TaxpayerLookupResult(TaxpayerLookupResult.Status.FOUND, record, TaxpayerRegistryConfiguration.MOCK_SOURCE);
    }
}
