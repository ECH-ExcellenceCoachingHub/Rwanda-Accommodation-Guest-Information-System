package rw.ragis.integration.internal;

import java.util.Arrays;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import rw.ragis.integration.TaxpayerLookupResult;
import rw.ragis.integration.TaxpayerRegistry;
import tools.jackson.databind.json.JsonMapper;

/**
 * Chooses the taxpayer registry adapter. The live RRA adapter does not exist yet: it requires an
 * authorized API specification, credentials and a data-sharing agreement (see
 * docs/integration/rra-taxpayer-registry.md). Selecting {@code live} therefore fails at startup
 * instead of silently falling back, and the synthetic mock is refused under the {@code prod} profile.
 */
@Configuration
class TaxpayerRegistryConfiguration {

    static final String MOCK_SOURCE = "MOCK_RRA_SYNTHETIC";
    static final String DISABLED_SOURCE = "RRA_INTEGRATION_DISABLED";

    @Bean
    TaxpayerRegistry taxpayerRegistry(TaxpayerRegistryProperties props, Environment env, JsonMapper json,
                                      IntegrationLog integrationLog) {
        TaxpayerRegistry delegate = switch (props.mode()) {
            case MOCK -> {
                if (Arrays.asList(env.getActiveProfiles()).contains("prod")) {
                    throw new IllegalStateException(
                            "The synthetic RRA taxpayer mock must not run under the prod profile.");
                }
                yield new MockTaxpayerRegistry(json);
            }
            case DISABLED -> tin -> TaxpayerLookupResult.unavailable(DISABLED_SOURCE);
            case LIVE -> throw new IllegalStateException("The live RRA taxpayer registry adapter is not available: "
                    + "it requires an authorized API specification and credentials. "
                    + "See docs/integration/rra-taxpayer-registry.md.");
        };
        return new LoggingTaxpayerRegistry(delegate, integrationLog, props.mode().name());
    }
}
