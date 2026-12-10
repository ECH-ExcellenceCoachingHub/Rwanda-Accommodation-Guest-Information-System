package rw.ragis.integration.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Modes of the identity services: mock (dev/test only), disabled (default) or live (not yet available). */
@ConfigurationProperties("ragis.integrations.identity")
record IdentityVerificationProperties(Provider nida, Provider dgie) {

    enum Mode { MOCK, DISABLED, LIVE }

    record Provider(Mode mode) {
        Provider {
            if (mode == null) {
                mode = Mode.DISABLED;
            }
        }
    }

    IdentityVerificationProperties {
        nida = nida == null ? new Provider(Mode.DISABLED) : nida;
        dgie = dgie == null ? new Provider(Mode.DISABLED) : dgie;
    }
}
