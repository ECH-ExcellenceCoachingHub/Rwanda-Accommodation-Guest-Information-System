package rw.ragis.taxintel.internal.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import rw.ragis.integration.TaxDeclarationSource.Declaration;
import rw.ragis.integration.TaxDeclarationSource.DeclarationResult;
import rw.ragis.integration.TaxDeclarationSource.Status;
import rw.ragis.taxintel.internal.app.TaxIntelligenceService.Indicator;

class IndicatorRulesTest {

    private final TaxIntelligenceService service = new TaxIntelligenceService(null, null, null, null, null, null,
            new TaxIntelProperties(10, 10), null, null);

    private static DeclarationResult declared(long nights) {
        return new DeclarationResult(Status.FOUND, new Declaration("999000001", YearMonth.of(2026, 11), nights, null, "RWF", null),
                "MOCK_RRA_DECLARATIONS_ILLUSTRATIVE");
    }

    @Test
    void consistentFiguresRaiseNothing() {
        assertThat(service.indicators(100, 200, 200, declared(195), 195L)).isEmpty();
    }

    @Test
    void declarationsBelowReportedBeyondToleranceSuggestAReview() {
        assertThat(service.indicators(100, 200, 200, declared(150), 150L)).containsExactly(Indicator.DECLARED_BELOW_REPORTED);
        assertThat(Indicator.DECLARED_BELOW_REPORTED.suggestsReview).isTrue();
        // Within the tolerance, or too small to be meaningful: nothing.
        assertThat(service.indicators(100, 200, 200, declared(181), 181L)).isEmpty();
        assertThat(service.indicators(100, 8, 8, declared(1), 1L)).isEmpty();
    }

    @Test
    void dataQualityAndMissingSourcesAreInformationOnly() {
        assertThat(service.indicators(80, 100, 60, new DeclarationResult(Status.UNAVAILABLE, null, "RRA_DECLARATIONS_DISABLED"), null))
                .containsExactly(Indicator.REPORTING_INCOMPLETE, Indicator.REPORTED_DIFFERS_FROM_RECORDS,
                        Indicator.DECLARATION_UNAVAILABLE);
        assertThat(Indicator.REPORTING_INCOMPLETE.suggestsReview).isFalse();
        assertThat(Indicator.DECLARATION_UNAVAILABLE.suggestsReview).isFalse();
        assertThat(service.indicators(100, 5, 5, new DeclarationResult(Status.NOT_FOUND, null, "x"), null))
                .containsExactly(Indicator.NO_DECLARATION);
    }
}
