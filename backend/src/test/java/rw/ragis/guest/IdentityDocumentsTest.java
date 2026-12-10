package rw.ragis.guest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import rw.ragis.guest.internal.app.IdentityDocuments;
import rw.ragis.integration.IdentityDocumentType;

class IdentityDocumentsTest {

    @Test
    void numbersAreNormalizedSoTheSameDocumentAlwaysMatches() {
        assertThat(IdentityDocuments.normalizeNumber(" 1 1990-8001 2345/6.7 ")).isEqualTo("119908001234567");
        assertThat(IdentityDocuments.normalizeNumber("ab 12345")).isEqualTo("AB12345");
        assertThat(IdentityDocuments.normalizeNumber(null)).isEmpty();
    }

    @Test
    void rwandanNationalIdNeedsSixteenDigits() {
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.NATIONAL_ID, "RWA", "9990000000000001")).isNull();
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.NATIONAL_ID, "RWA", "999000000000001"))
                .contains("16 digits").doesNotContain("999000000000001");
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.NATIONAL_ID, "RWA", "99900000000000AB")).isNotNull();
        // Foreign national IDs follow the generic rule.
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.NATIONAL_ID, "UGA", "CM12345XYZ")).isNull();
    }

    @Test
    void passportAndOtherDocumentRules() {
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.PASSPORT, "KEN", "SYNKE0001")).isNull();
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.PASSPORT, "KEN", "AB12")).isNotNull();
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.REFUGEE_ID, "RWA", "R123")).isNull();
        assertThat(IdentityDocuments.formatProblem(IdentityDocumentType.REFUGEE_ID, "RWA", "R12")).isNotNull();
    }

    @Test
    void indexInputIdentifiesTypeCountryAndNumber() {
        assertThat(IdentityDocuments.indexInput(IdentityDocumentType.PASSPORT, "KEN", "A1"))
                .isNotEqualTo(IdentityDocuments.indexInput(IdentityDocumentType.PASSPORT, "UGA", "A1"))
                .isNotEqualTo(IdentityDocuments.indexInput(IdentityDocumentType.NATIONAL_ID, "KEN", "A1"));
        assertThat(IdentityDocuments.last4("9990000000000001")).isEqualTo("0001");
        assertThat(IdentityDocuments.last4("AB1")).isEqualTo("AB1");
    }

    @Test
    void namesCompareIgnoringCaseAccentsAndPunctuation() {
        assertThat(IdentityDocuments.comparableName("  Jean-Marie  Ndayishimiye "))
                .isEqualTo(IdentityDocuments.comparableName("JEAN MARIE ndayishimiye"));
        assertThat(IdentityDocuments.comparableName("Éric")).isEqualTo("ERIC");
        assertThat(IdentityDocuments.cleanName("  Keza   Amani ")).isEqualTo("Keza Amani");
    }
}
