package rw.ragis.security;

/**
 * Realm roles. Each role belongs to exactly one institution; a role presented together with a
 * different institution claim is ignored (see {@link RagisPrincipal#fromClaims}).
 */
public enum RagisRole {
    HOTEL_MANAGER(Institution.HOTEL),
    HOTEL_RECEPTIONIST(Institution.HOTEL),
    RNP_OFFICER(Institution.RNP),
    RNP_SUPERVISOR(Institution.RNP),
    RRA_ANALYST(Institution.RRA),
    RRA_SUPERVISOR(Institution.RRA),
    PLATFORM_ADMIN(Institution.PLATFORM),
    SECURITY_AUDITOR(Institution.PLATFORM);

    private final Institution institution;

    RagisRole(Institution institution) {
        this.institution = institution;
    }

    public Institution institution() {
        return institution;
    }

    public String authority() {
        return "ROLE_" + name();
    }
}
