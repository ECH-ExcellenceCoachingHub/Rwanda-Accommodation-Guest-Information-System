package rw.ragis.integration.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Test-only access to the package-private adapter wiring of the integration module. */
public final class TaxpayerRegistryTestAccess {

    private TaxpayerRegistryTestAccess() {
    }

    @Configuration
    @EnableConfigurationProperties(TaxpayerRegistryProperties.class)
    @Import({TaxpayerRegistryConfiguration.class, IntegrationLog.class})
    public static class Config {
    }
}
