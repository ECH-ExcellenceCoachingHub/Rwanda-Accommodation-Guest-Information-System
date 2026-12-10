package rw.ragis.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RagisPrincipalTest {

    @Test
    void keepsOnlyRolesOfTheClaimedInstitution() {
        RagisPrincipal p = RagisPrincipal.fromClaims(Map.of("sub", "u1", "institution", "RNP",
                "realm_access", Map.of("roles", List.of("RNP_OFFICER", "PLATFORM_ADMIN", "default-roles-ragis"))));
        assertThat(p.roles()).containsExactly(RagisRole.RNP_OFFICER);
        assertThat(p.institution()).isEqualTo(Institution.RNP);
    }

    @Test
    void missingOrUnknownInstitutionYieldsNoRoles() {
        RagisPrincipal none = RagisPrincipal.fromClaims(Map.of("sub", "u1",
                "realm_access", Map.of("roles", List.of("PLATFORM_ADMIN"))));
        RagisPrincipal unknown = RagisPrincipal.fromClaims(Map.of("sub", "u1", "institution", "rnp",
                "realm_access", Map.of("roles", List.of("RNP_OFFICER"))));
        assertThat(none.roles()).isEmpty();
        assertThat(unknown.roles()).isEmpty();
    }

    @Test
    void readsJurisdictionClaims() {
        RagisPrincipal p = RagisPrincipal.fromClaims(Map.of("sub", "u1", "institution", "RNP",
                "jurisdiction_province", "Kigali City", "jurisdiction_district", "Gasabo"));
        assertThat(p.jurisdiction()).isEqualTo(new Jurisdiction("Kigali City", "Gasabo"));
    }
}
