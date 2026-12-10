package rw.ragis.hotelops.internal.app;

import java.util.UUID;
import org.springframework.stereotype.Component;
import rw.ragis.accommodation.FacilityWorkplaces;
import rw.ragis.accommodation.FacilityWorkplaces.Workplace;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;

/**
 * Authorization for hotel operations: the caller must currently work at the facility; inventory
 * management and voiding additionally require the facility manager. Facilities outside the
 * caller's assignments are "not found" and the attempt is audited.
 */
@Component
class HotelWorkplace {

    record Actor(RagisPrincipal principal, Workplace workplace) {
        String subject() {
            return principal.subject();
        }
    }

    private final FacilityWorkplaces workplaces;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;

    HotelWorkplace(FacilityWorkplaces workplaces, CurrentUser currentUser, AuditRecorder audit) {
        this.workplaces = workplaces;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    Actor staff(UUID facilityId, String action) {
        RagisPrincipal principal = currentUser.get();
        Workplace workplace = workplaces.workplace(principal, facilityId).orElseThrow(() -> {
            audit.recordIndependently(AuditEntry.denied(action, "FACILITY", facilityId, null));
            return new NotFoundException("facility");
        });
        return new Actor(principal, workplace);
    }

    Actor manager(UUID facilityId, String action) {
        Actor actor = staff(facilityId, action);
        if (!actor.workplace().manager()) {
            audit.recordIndependently(AuditEntry.denied(action, "FACILITY", facilityId, facilityId));
            throw new ForbiddenException("hotel-ops.manager-only", "Only the facility manager may do this.");
        }
        return actor;
    }

    Actor operational(UUID facilityId, String action) {
        Actor actor = staff(facilityId, action);
        if (!actor.workplace().operational()) {
            throw new BusinessRuleException("hotel-ops.facility-not-operational",
                    "Guests can be checked in only while the facility is active.");
        }
        return actor;
    }
}
