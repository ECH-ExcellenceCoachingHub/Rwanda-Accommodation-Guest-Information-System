package rw.ragis.integration.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import rw.ragis.integration.TaxDeclarationSource;
import rw.ragis.integration.TaxDeclarationSource.Declaration;
import rw.ragis.integration.TaxDeclarationSource.DeclarationResult;
import rw.ragis.integration.TaxDeclarationSource.Status;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Chooses the tax declaration source (assumption A-20). {@code live} fails at startup until an
 * authorised RRA interface exists; {@code mock} serves the ILLUSTRATIVE dataset and is refused
 * under the {@code prod} profile; {@code disabled} (default) answers UNAVAILABLE.
 */
@Configuration
class TaxDeclarationConfiguration {

    static final String MOCK_SOURCE = "MOCK_RRA_DECLARATIONS_ILLUSTRATIVE";
    static final String DISABLED_SOURCE = "RRA_DECLARATIONS_DISABLED";

    record Row(String tin, String period, Long declaredRoomNights, BigDecimal declaredAccommodationTurnover,
               String currency, LocalDate filedOn) {
    }

    @Bean
    TaxDeclarationSource taxDeclarationSource(TaxDeclarationProperties props, Environment env, JsonMapper json, IntegrationLog log) {
        TaxDeclarationSource delegate = switch (props.mode()) {
            case MOCK -> {
                if (Arrays.asList(env.getActiveProfiles()).contains("prod")) {
                    throw new IllegalStateException("The illustrative RRA declaration mock must not run under the prod profile.");
                }
                Map<String, Declaration> data = load(json);
                yield (tin, period) -> {
                    Declaration d = data.get(tin + "|" + period);
                    return new DeclarationResult(d == null ? Status.NOT_FOUND : Status.FOUND, d, MOCK_SOURCE);
                };
            }
            case DISABLED -> (tin, period) -> new DeclarationResult(Status.UNAVAILABLE, null, DISABLED_SOURCE);
            case LIVE -> throw new IllegalStateException("The live RRA declaration adapter is not available: it requires "
                    + "an authorised interface specification and a data-sharing agreement.");
        };
        String mode = props.mode().name();
        return (tin, period) -> {
            long started = System.nanoTime();
            DeclarationResult result = delegate.accommodationDeclaration(tin, period);
            log.record("RRA_DECLARATIONS", mode, "accommodationDeclaration", result.status().name(),
                    (System.nanoTime() - started) / 1_000_000, tin + "|" + period, null);
            return result;
        };
    }

    private static Map<String, Declaration> load(JsonMapper json) {
        try (InputStream in = TaxDeclarationConfiguration.class.getResourceAsStream("/mock/rra-declarations-illustrative.json")) {
            if (in == null) {
                throw new IllegalStateException("Illustrative declaration dataset missing from classpath");
            }
            List<Row> rows = json.readValue(in, new TypeReference<List<Row>>() {
            });
            return rows.stream().map(r -> new Declaration(r.tin(), YearMonth.parse(r.period()), r.declaredRoomNights(),
                            r.declaredAccommodationTurnover(), r.currency(), r.filedOn()))
                    .collect(Collectors.toUnmodifiableMap(d -> d.tin() + "|" + d.period(), Function.identity()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
