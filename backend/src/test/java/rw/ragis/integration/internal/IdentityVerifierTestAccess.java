package rw.ragis.integration.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Test-only access to the package-private identity adapter wiring. */
public final class IdentityVerifierTestAccess {

    private IdentityVerifierTestAccess() {
    }

    @Configuration
    @EnableConfigurationProperties(IdentityVerificationProperties.class)
    @Import({IdentityVerifierConfiguration.class, IntegrationLog.class})
    public static class Config {
    }
}
