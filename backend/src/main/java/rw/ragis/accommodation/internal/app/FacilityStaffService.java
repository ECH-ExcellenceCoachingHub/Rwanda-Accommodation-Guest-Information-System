package rw.ragis.accommodation.internal.app;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.internal.domain.FacilityRole;
import rw.ragis.accommodation.internal.domain.FacilityStaff;
import rw.ragis.accommodation.internal.domain.FacilityStaffRepository;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;

/**
 * Facility staff assignments (the ABAC attribute that scopes hotel users). Accounts themselves are
 * provisioned in the identity provider; this service links an existing account (by OIDC subject)
 * to a facility with a facility role.
 */
@Service
public class FacilityStaffService {

    private final FacilityService facilities;
    private final FacilityStaffRepository staff;
    private final FacilityAccessPolicy policy;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;

    FacilityStaffService(FacilityService facilities, FacilityStaffRepository staff, FacilityAccessPolicy policy,
                         CurrentUser currentUser, AuditRecorder audit) {
        this.facilities = facilities;
        this.staff = staff;
        this.policy = policy;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional
    public List<FacilityStaff> list(UUID facilityId) {
        RagisPrincipal actor = currentUser.get();
        facilities.getVisible(facilityId);
        requireStaffManagement(actor, facilityId);
        return staff.findByFacilityIdOrderByGrantedAtDesc(facilityId);
    }

    @Transactional
    public FacilityStaff assign(UUID facilityId, String userSubject, String displayName, FacilityRole role) {
        RagisPrincipal actor = currentUser.get();
        facilities.getVisible(facilityId);
        requireStaffManagement(actor, facilityId);
        if (staff.findByFacilityIdAndUserSubjectAndActiveTrue(facilityId, userSubject).isPresent()) {
            throw new ConflictException("staff.already-assigned", "This user is already assigned to the facility.");
        }
        FacilityStaff assignment = staff.save(new FacilityStaff(facilityId, userSubject, displayName, role,
                actor.subject()));
        audit.record(AuditEntry.success("STAFF_ASSIGNED", "FACILITY_STAFF", assignment.getId(), facilityId,
                Map.of("facilityRole", role.name())));
        return assignment;
    }

    @Transactional
    public FacilityStaff revoke(UUID facilityId, UUID assignmentId) {
        RagisPrincipal actor = currentUser.get();
        facilities.getVisible(facilityId);
        requireStaffManagement(actor, facilityId);
        FacilityStaff assignment = staff.findByIdAndFacilityId(assignmentId, facilityId)
                .orElseThrow(() -> new NotFoundException("staff-assignment"));
        if (!assignment.isActive()) {
            throw new BusinessRuleException("staff.already-revoked", "This assignment is already revoked.");
        }
        if (assignment.getFacilityRole() == FacilityRole.FACILITY_MANAGER
                && staff.countByFacilityIdAndFacilityRoleAndActiveTrue(facilityId, FacilityRole.FACILITY_MANAGER) <= 1) {
            throw new BusinessRuleException("staff.last-manager",
                    "A facility must keep at least one active manager. Assign a replacement first.");
        }
        assignment.revoke(actor.subject());
        audit.record(AuditEntry.success("STAFF_REVOKED", "FACILITY_STAFF", assignmentId, facilityId,
                Map.of("facilityRole", assignment.getFacilityRole().name())));
        return assignment;
    }

    private void requireStaffManagement(RagisPrincipal actor, UUID facilityId) {
        if (!policy.canManageStaff(actor, facilityId)) {
            throw new ForbiddenException("staff.not-permitted", "You are not permitted to manage staff for this facility.");
        }
    }
}
