package rw.ragis;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.util.List;
import java.util.Map;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rw.ragis.security.internal.RagisAuthoritiesConverter;

/**
 * Synthetic users mirroring the development Keycloak realm. Tokens go through the production
 * authorities converter, so institution/role consistency rules apply in tests too.
 */
public final class TestUsers {

    public static final String MANAGER_A = "11111111-0000-4000-8000-00000000000a";
    public static final String MANAGER_B = "11111111-0000-4000-8000-00000000000b";
    public static final String RECEPTIONIST = "11111111-0000-4000-8000-00000000000c";

    private TestUsers() {
    }

    public static RequestPostProcessor managerA() {
        return user(MANAGER_A, "manager.a", "HOTEL", null, null, "HOTEL_MANAGER");
    }

    public static RequestPostProcessor managerB() {
        return user(MANAGER_B, "manager.b", "HOTEL", null, null, "HOTEL_MANAGER");
    }

    public static RequestPostProcessor receptionist() {
        return user(RECEPTIONIST, "receptionist", "HOTEL", null, null, "HOTEL_RECEPTIONIST");
    }

    public static RequestPostProcessor rnpGasaboOfficer() {
        return user("22222222-0000-4000-8000-000000000001", "rnp.gasabo", "RNP", "Kigali City", "Gasabo", "RNP_OFFICER");
    }

    public static RequestPostProcessor rnpKigaliSupervisor() {
        return user("22222222-0000-4000-8000-000000000002", "rnp.kigali", "RNP", "Kigali City", null, "RNP_SUPERVISOR");
    }

    public static RequestPostProcessor rnpNorthernSupervisor() {
        return user("22222222-0000-4000-8000-000000000003", "rnp.north", "RNP", "Northern", null, "RNP_SUPERVISOR");
    }

    public static RequestPostProcessor rnpWithoutJurisdiction() {
        return user("22222222-0000-4000-8000-000000000004", "rnp.nojur", "RNP", null, null, "RNP_OFFICER");
    }

    public static RequestPostProcessor rraAnalyst() {
        return user("33333333-0000-4000-8000-000000000001", "rra.analyst", "RRA", null, null, "RRA_ANALYST");
    }

    public static RequestPostProcessor platformAdmin() {
        return user("44444444-0000-4000-8000-000000000001", "platform.admin", "PLATFORM", null, null, "PLATFORM_ADMIN");
    }

    public static RequestPostProcessor securityAuditor() {
        return user("44444444-0000-4000-8000-000000000002", "auditor", "PLATFORM", null, null, "SECURITY_AUDITOR");
    }

    /** A hotel account wrongly given an RNP role: the role must be ignored. */
    public static RequestPostProcessor misprovisionedHotelUser() {
        return user("55555555-0000-4000-8000-000000000001", "misprovisioned", "HOTEL", null, null,
                "RNP_SUPERVISOR", "HOTEL_MANAGER_TYPO");
    }

    public static RequestPostProcessor user(String subject, String username, String institution, String province,
                                            String district, String... roles) {
        return jwt().jwt(builder -> {
            builder.subject(subject).claim("preferred_username", username)
                    .claim("realm_access", Map.of("roles", List.of(roles)));
            if (institution != null) {
                builder.claim("institution", institution);
            }
            if (province != null) {
                builder.claim("jurisdiction_province", province);
            }
            if (district != null) {
                builder.claim("jurisdiction_district", district);
            }
        }).authorities(new RagisAuthoritiesConverter());
    }
}
