package rw.ragis.security;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The authenticated caller as RAGIS understands it: identity, institution, effective roles and
 * geographic jurisdiction. Built only from the validated access token.
 */
public record RagisPrincipal(String subject, String username, Institution institution, Set<RagisRole> roles,
                             Jurisdiction jurisdiction) {

    public RagisPrincipal {
        roles = roles.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(roles));
    }

    public boolean hasRole(RagisRole role) {
        return roles.contains(role);
    }

    public boolean hasAnyRole(Collection<RagisRole> candidates) {
        return candidates.stream().anyMatch(roles::contains);
    }

    public boolean isInstitution(Institution value) {
        return institution == value;
    }

    /**
     * Derives the principal from token claims. Roles that do not belong to the claimed
     * institution are dropped, and a missing or unknown institution yields no roles at all, so a
     * mis-provisioned account fails closed instead of gaining cross-institution access.
     */
    public static RagisPrincipal fromClaims(Map<String, Object> claims) {
        String subject = string(claims.get("sub"));
        String username = string(claims.get("preferred_username"));
        Institution institution = parseInstitution(string(claims.get("institution")));
        Set<RagisRole> roles = EnumSet.noneOf(RagisRole.class);
        if (institution != null && claims.get("realm_access") instanceof Map<?, ?> realmAccess
                && realmAccess.get("roles") instanceof Collection<?> raw) {
            for (Object r : raw) {
                for (RagisRole role : RagisRole.values()) {
                    if (role.name().equals(r) && role.institution() == institution) {
                        roles.add(role);
                    }
                }
            }
        }
        Jurisdiction jurisdiction = new Jurisdiction(string(claims.get("jurisdiction_province")),
                string(claims.get("jurisdiction_district")));
        return new RagisPrincipal(subject, username, institution, roles, jurisdiction);
    }

    private static Institution parseInstitution(String value) {
        if (value == null) {
            return null;
        }
        for (Institution i : Institution.values()) {
            if (i.name().equals(value)) {
                return i;
            }
        }
        return null;
    }

    private static String string(Object value) {
        if (value instanceof Collection<?> c) {
            return c.isEmpty() ? null : String.valueOf(c.iterator().next());
        }
        return value == null ? null : value.toString();
    }
}
