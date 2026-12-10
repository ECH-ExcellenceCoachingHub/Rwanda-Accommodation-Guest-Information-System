package rw.ragis.integration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.mockito.Mockito;
import rw.ragis.integration.internal.TaxpayerRegistryTestAccess;
import tools.jackson.databind.json.JsonMapper;

/** Adapter selection must fail closed: no live adapter yet, no synthetic data in production. */
class TaxpayerRegistryConfigurationTest {

    @Configuration
    @Import(TaxpayerRegistryTestAccess.Config.class)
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

    @Test
    void liveModeRefusesToStartWithoutAnAuthorizedAdapter() {
        runner.withPropertyValues("ragis.integrations.rra.taxpayer-registry.mode=live")
                .run(ctx -> assertThat(ctx).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("not available"));
    }

    @Test
    void mockModeIsRefusedUnderProdProfile() {
        runner.withPropertyValues("ragis.integrations.rra.taxpayer-registry.mode=mock", "spring.profiles.active=prod")
                .run(ctx -> assertThat(ctx).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("prod profile"));
    }

    @Test
    void disabledModeReportsUnavailable() {
        runner.withPropertyValues("ragis.integrations.rra.taxpayer-registry.mode=disabled")
                .run(ctx -> assertThat(ctx.getBean(TaxpayerRegistry.class).lookup("999000001").status())
                        .isEqualTo(TaxpayerLookupResult.Status.UNAVAILABLE));
    }

    @Test
    void mockModeServesLabelledSyntheticRecords() {
        runner.withPropertyValues("ragis.integrations.rra.taxpayer-registry.mode=mock").run(ctx -> {
            TaxpayerLookupResult result = ctx.getBean(TaxpayerRegistry.class).lookup("999000001");
            assertThat(result.status()).isEqualTo(TaxpayerLookupResult.Status.FOUND);
            assertThat(result.source()).isEqualTo("MOCK_RRA_SYNTHETIC");
            assertThat(result.record().legalName()).contains("SYNTHETIC").contains("TEST DATA");
            assertThat(ctx.getBean(TaxpayerRegistry.class).lookup("123456789").status())
                    .isEqualTo(TaxpayerLookupResult.Status.NOT_FOUND);
        });
    }
}
