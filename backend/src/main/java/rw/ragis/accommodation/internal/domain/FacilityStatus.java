package rw.ragis.accommodation.internal.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Facility lifecycle. Only ACTIVE facilities may register guests (enforced by the stay module).
 *
 * <pre>
 * PENDING_VERIFICATION -> ACTIVE | REJECTED
 * ACTIVE               -> SUSPENDED | CLOSED
 * SUSPENDED            -> ACTIVE | CLOSED
 * REJECTED             -> PENDING_VERIFICATION   (resubmission by the facility manager)
 * CLOSED               -> (terminal)
 * </pre>
 */
public enum FacilityStatus {
    PENDING_VERIFICATION,
    ACTIVE,
    SUSPENDED,
    REJECTED,
    CLOSED;

    private static final Map<FacilityStatus, Set<FacilityStatus>> ALLOWED = Map.of(
            PENDING_VERIFICATION, EnumSet.of(ACTIVE, REJECTED),
            ACTIVE, EnumSet.of(SUSPENDED, CLOSED),
            SUSPENDED, EnumSet.of(ACTIVE, CLOSED),
            REJECTED, EnumSet.of(PENDING_VERIFICATION),
            CLOSED, EnumSet.noneOf(FacilityStatus.class));

    public boolean canTransitionTo(FacilityStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    /** Transitions performed by the verification authority (as opposed to the facility itself). */
    public static boolean isVerifierTransition(FacilityStatus target) {
        return target != PENDING_VERIFICATION;
    }
}
