package rw.ragis.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class JurisdictionTest {

    @Test
    void districtJurisdictionCoversOnlyThatDistrict() {
        Jurisdiction j = new Jurisdiction("Kigali City", "Gasabo");
        assertThat(j.covers("Kigali City", "Gasabo")).isTrue();
        assertThat(j.covers("Kigali City", "gasabo")).isTrue();
        assertThat(j.covers("Kigali City", "Kicukiro")).isFalse();
        assertThat(j.covers("Northern", "Gasabo")).isFalse();
    }

    @Test
    void provinceJurisdictionCoversAllItsDistricts() {
        Jurisdiction j = new Jurisdiction("  Kigali   City ", null);
        assertThat(j.covers("Kigali City", "Kicukiro")).isTrue();
        assertThat(j.covers("Northern", "Musanze")).isFalse();
    }

    @Test
    void emptyJurisdictionCoversNothing() {
        assertThat(Jurisdiction.NONE.covers("Kigali City", "Gasabo")).isFalse();
        assertThat(new Jurisdiction(" ", "").isEmpty()).isTrue();
    }

    @Test
    void nationalMustBeExplicit() {
        Jurisdiction national = new Jurisdiction("national", null);
        assertThat(national.isNational()).isTrue();
        assertThat(national.covers("Western", "Rubavu")).isTrue();
    }
}
