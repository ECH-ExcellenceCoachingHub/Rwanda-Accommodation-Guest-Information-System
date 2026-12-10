package rw.ragis.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import rw.ragis.integration.IdentityVerificationResult.Outcome;
import rw.ragis.integration.internal.IdentityVerifierTestAccess;
import tools.jackson.databind.json.JsonMapper;

/** Identity service selection fails closed and routes each document to the responsible service. */
class IdentityVerifierConfigurationTest {

    @Configuration
    @Import(IdentityVerifierTestAccess.Config.class)
    static class Infra {
        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        JdbcClient jdbcClient() {
            return Mockito.mock(JdbcClient.class, Mockito.RETURNS_DEEP_STUBS);
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Infra.class);

    private static IdentityVerificationRequest request(IdentityDocumentType type, String country, String number,
                                                       String given, String surname, String dob) {
        return new IdentityVerificationRequest(type, country, number, given, surname, LocalDate.parse(dob), "ref");
    }

    @Test
    void liveModesRefuseToStart() {
        runner.withPropertyValues("ragis.integrations.identity.nida.mode=live")
                .run(ctx -> assertThat(ctx).hasFailed().getFailure().rootCause().hasMessageContaining("NIDA adapter is not available"));
        runner.withPropertyValues("ragis.integrations.identity.dgie.mode=live")
                .run(ctx -> assertThat(ctx).hasFailed().getFailure().rootCause().hasMessageContaining("DGIE adapter is not available"));
    }

    @Test
    void mocksAreRefusedUnderProdProfile() {
        runner.withPropertyValues("ragis.integrations.identity.nida.mode=mock", "spring.profiles.active=prod")
                .run(ctx -> assertThat(ctx).hasFailed().getFailure().rootCause().hasMessageContaining("prod profile"));
    }

    @Test
    void disabledByDefaultReportsUnavailable() {
        runner.run(ctx -> {
            IdentityVerificationResult r = ctx.getBean(IdentityVerifier.class).verify(request(
                    IdentityDocumentType.NATIONAL_ID, "RWA", "9990000000000001", "Synthetic Amani", "TESTPERSON", "1990-04-12"));
            assertThat(r.outcome()).isEqualTo(Outcome.UNAVAILABLE);
            assertThat(r.source()).isEqualTo("NIDA_INTEGRATION_DISABLED");
        });
    }

    @Test
    void mocksRouteAndLabelEveryResult() {
        runner.withPropertyValues("ragis.integrations.identity.nida.mode=mock", "ragis.integrations.identity.dgie.mode=mock")
                .run(ctx -> {
                    IdentityVerifier verifier = ctx.getBean(IdentityVerifier.class);
                    IdentityVerificationResult nid = verifier.verify(request(IdentityDocumentType.NATIONAL_ID, "RWA",
                            "9990000000000001", "synthetic amani", "Testperson", "1990-04-12"));
                    assertThat(nid.outcome()).isEqualTo(Outcome.VERIFIED);
                    assertThat(nid.provider()).isEqualTo("NIDA");
                    assertThat(nid.source()).isEqualTo("MOCK_NIDA_SYNTHETIC");
                    assertThat(nid.synthetic()).isTrue();

                    assertThat(verifier.verify(request(IdentityDocumentType.NATIONAL_ID, "RWA", "9990000000000001",
                            "Synthetic Amani", "TESTPERSON", "1991-04-12")).outcome()).isEqualTo(Outcome.MISMATCH);
                    assertThat(verifier.verify(request(IdentityDocumentType.NATIONAL_ID, "RWA", "9991234567890123",
                            "A", "B", "1990-01-01")).outcome()).isEqualTo(Outcome.NOT_FOUND);
                    assertThat(verifier.verify(request(IdentityDocumentType.NATIONAL_ID, "RWA", "9999999999999999",
                            "A", "B", "1990-01-01")).outcome()).isEqualTo(Outcome.UNAVAILABLE);

                    IdentityVerificationResult passport = verifier.verify(request(IdentityDocumentType.PASSPORT, "KEN",
                            "SYNKE0001", "Synthetic Wanjiru", "TESTTRAVELLER", "1992-02-14"));
                    assertThat(passport.outcome()).isEqualTo(Outcome.VERIFIED);
                    assertThat(passport.source()).isEqualTo("MOCK_DGIE_SYNTHETIC");

                    assertThat(verifier.verify(request(IdentityDocumentType.REFUGEE_ID, "RWA", "R1234", "A", "B",
                            "1990-01-01")).outcome()).isEqualTo(Outcome.NOT_SUPPORTED);
                    assertThat(verifier.verify(request(IdentityDocumentType.NATIONAL_ID, "UGA", "CM1234", "A", "B",
                            "1990-01-01")).outcome()).isEqualTo(Outcome.NOT_SUPPORTED);
                });
    }

    @Test
    void requestsNeverPrintPersonalData() {
        assertThat(request(IdentityDocumentType.NATIONAL_ID, "RWA", "9990000000000001", "Synthetic Amani", "TESTPERSON",
                "1990-04-12").toString()).doesNotContain("9990000000000001").doesNotContain("Amani");
    }
}
