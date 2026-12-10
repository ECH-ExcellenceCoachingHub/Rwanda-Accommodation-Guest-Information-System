package rw.ragis.integration.internal;

import java.util.Arrays;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.integration.IdentityVerificationResult;
import rw.ragis.integration.IdentityVerificationResult.Outcome;
import rw.ragis.integration.IdentityVerifier;
import tools.jackson.databind.json.JsonMapper;

/**
 * Routes verification requests to the responsible national service (assumption A-10):
 *
 * <ul>
 *   <li>Rwandan national ID ({@code NATIONAL_ID}, {@code RWA}) - NIDA</li>
 *   <li>Passports (any issuing country) and Rwandan residence permits - DGIE</li>
 *   <li>Everything else (refugee IDs, foreign national IDs) - not supported; recorded unverified</li>
 * </ul>
 *
 * Neither live adapter exists yet: they need authorized API specifications, credentials and
 * data-sharing agreements (dependencies D-02 and D-03). Selecting {@code live} fails at startup;
 * the synthetic mocks are refused under the {@code prod} profile.
 */
@Configuration
class IdentityVerifierConfiguration {

    static final String NIDA = "NIDA";
    static final String DGIE = "DGIE";

    @Bean
    IdentityVerifier identityVerifier(IdentityVerificationProperties props, Environment env, JsonMapper json,
                                      IntegrationLog integrationLog) {
        IdentityVerifier nida = provider(NIDA, props.nida().mode(), env, integrationLog, () ->
                new MockIdentityRegistry(json, "/mock/nida-identities-synthetic.json", NIDA,
                        "MOCK_NIDA_SYNTHETIC", "9999999999999999"));
        IdentityVerifier dgie = provider(DGIE, props.dgie().mode(), env, integrationLog, () ->
                new MockIdentityRegistry(json, "/mock/dgie-documents-synthetic.json", DGIE,
                        "MOCK_DGIE_SYNTHETIC", "SYNUNAVAIL"));
        return request -> {
            boolean rwandan = "RWA".equals(request.issuingCountry());
            if (request.documentType() == IdentityDocumentType.NATIONAL_ID && rwandan) {
                return nida.verify(request);
            }
            if (request.documentType() == IdentityDocumentType.PASSPORT
                    || (request.documentType() == IdentityDocumentType.RESIDENCE_PERMIT && rwandan)) {
                return dgie.verify(request);
            }
            return new IdentityVerificationResult(Outcome.NOT_SUPPORTED, "NONE", "NO_VERIFICATION_SERVICE");
        };
    }

    private static IdentityVerifier provider(String name, IdentityVerificationProperties.Mode mode, Environment env,
                                             IntegrationLog log, java.util.function.Supplier<IdentityVerifier> mock) {
        IdentityVerifier delegate = switch (mode) {
            case MOCK -> {
                if (Arrays.asList(env.getActiveProfiles()).contains("prod")) {
                    throw new IllegalStateException("The synthetic " + name + " mock must not run under the prod profile.");
                }
                yield mock.get();
            }
            case DISABLED -> request -> new IdentityVerificationResult(Outcome.UNAVAILABLE, name,
                    name + "_INTEGRATION_DISABLED");
            case LIVE -> throw new IllegalStateException("The live " + name + " adapter is not available: it requires "
                    + "an authorized API specification, credentials and a data-sharing agreement. "
                    + "See docs/integration/identity-verification.md.");
        };
        return new LoggingIdentityVerifier(delegate, log, name, mode.name());
    }
}
