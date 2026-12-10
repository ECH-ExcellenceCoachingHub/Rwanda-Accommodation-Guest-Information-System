package rw.ragis.integration.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("ragis.integrations.rra.taxpayer-registry")
record TaxpayerRegistryProperties(Mode mode) {

    enum Mode { MOCK, DISABLED, LIVE }

    TaxpayerRegistryProperties {
        if (mode == null) {
            mode = Mode.DISABLED;
        }
    }
}
