package rw.ragis.integration.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code mock} (illustrative data, not in prod), {@code disabled} (default) or {@code live} (refused). */
@ConfigurationProperties("ragis.integrations.rra.declarations")
record TaxDeclarationProperties(TaxpayerRegistryProperties.Mode mode) {

    TaxDeclarationProperties {
        mode = mode == null ? TaxpayerRegistryProperties.Mode.DISABLED : mode;
    }
}
