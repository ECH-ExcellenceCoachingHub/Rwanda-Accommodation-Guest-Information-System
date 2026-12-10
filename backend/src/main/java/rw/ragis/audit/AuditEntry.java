package rw.ragis.audit;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One auditable action. {@code details} must contain only non-sensitive context (statuses, counts,
 * filter names) - never identity document numbers, names or other personal data.
 *
 * @param action       stable verb-style code, e.g. {@code FACILITY_REGISTERED}
 * @param resourceType e.g. {@code FACILITY}
 * @param resourceId   identifier of the resource (a RAGIS UUID, never a personal identifier)
 * @param facilityId   facility the action relates to, when any (enables facility audit history)
 */
public record AuditEntry(String action, String resourceType, String resourceId, UUID facilityId,
                         AuditOutcome outcome, Map<String, Object> details) {

    public AuditEntry {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(resourceType, "resourceType");
        Objects.requireNonNull(outcome, "outcome");
        details = details == null ? Map.of() : Map.copyOf(details);
    }

    public static AuditEntry success(String action, String resourceType, Object resourceId, UUID facilityId,
                                     Map<String, Object> details) {
        return new AuditEntry(action, resourceType, resourceId == null ? null : resourceId.toString(), facilityId,
                AuditOutcome.SUCCESS, details);
    }

    public static AuditEntry denied(String action, String resourceType, Object resourceId, UUID facilityId) {
        return new AuditEntry(action, resourceType, resourceId == null ? null : resourceId.toString(), facilityId,
                AuditOutcome.DENIED, Map.of());
    }
}
