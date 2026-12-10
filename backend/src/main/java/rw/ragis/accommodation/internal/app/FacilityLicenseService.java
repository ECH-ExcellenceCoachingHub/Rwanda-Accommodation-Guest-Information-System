package rw.ragis.accommodation.internal.app;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.internal.domain.Facility;
import rw.ragis.accommodation.internal.domain.FacilityLicense;
import rw.ragis.accommodation.internal.domain.FacilityLicenseRepository;
import rw.ragis.accommodation.internal.domain.LicenseVerificationStatus;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;

/** Operating licences: submitted by the facility manager, decided by the verification authority. */
@Service
public class FacilityLicenseService {

    public record SubmitLicense(String licenseType, String licenseNumber, String issuingAuthority,
                                LocalDate issuedOn, LocalDate expiresOn) {
    }

    private final FacilityService facilities;
    private final FacilityLicenseRepository licenses;
    private final FacilityAccessPolicy policy;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;

    FacilityLicenseService(FacilityService facilities, FacilityLicenseRepository licenses, FacilityAccessPolicy policy,
                           CurrentUser currentUser, AuditRecorder audit) {
        this.facilities = facilities;
        this.licenses = licenses;
        this.policy = policy;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional
    public List<FacilityLicense> list(UUID facilityId) {
        facilities.getVisible(facilityId);
        return licenses.findByFacilityIdOrderBySubmittedAtDesc(facilityId);
    }

    @Transactional
    public FacilityLicense submit(UUID facilityId, SubmitLicense command) {
        RagisPrincipal actor = currentUser.get();
        facilities.getVisible(facilityId);
        if (!policy.isFacilityManager(actor, facilityId)) {
            throw new ForbiddenException("facility.not-manager", "Only the facility manager may submit licences.");
        }
        if (licenses.existsByFacilityIdAndIssuingAuthorityAndLicenseNumber(facilityId,
                command.issuingAuthority().strip(), command.licenseNumber().strip())) {
            throw new ConflictException("license.duplicate", "This licence has already been submitted.");
        }
        FacilityLicense license = licenses.save(new FacilityLicense(facilityId, command.licenseType().strip(),
                command.licenseNumber().strip(), command.issuingAuthority().strip(), command.issuedOn(),
                command.expiresOn(), actor.subject()));
        audit.record(AuditEntry.success("LICENSE_SUBMITTED", "FACILITY_LICENSE", license.getId(), facilityId, Map.of()));
        return license;
    }

    @Transactional
    public FacilityLicense decide(UUID facilityId, UUID licenseId, LicenseVerificationStatus decision, String note) {
        RagisPrincipal actor = currentUser.get();
        Facility facility = facilities.getVisible(facilityId);
        if (!policy.canVerify(actor, facility)) {
            audit.recordIndependently(AuditEntry.denied("LICENSE_DECIDED", "FACILITY_LICENSE", licenseId, facilityId));
            throw new ForbiddenException("license.decision-not-permitted",
                    "You are not permitted to verify licences for this facility.");
        }
        FacilityLicense license = licenses.findByIdAndFacilityId(licenseId, facilityId)
                .orElseThrow(() -> new NotFoundException("license"));
        license.decide(decision, note, actor.subject());
        audit.record(AuditEntry.success("LICENSE_DECIDED", "FACILITY_LICENSE", licenseId, facilityId,
                Map.of("decision", decision.name())));
        return license;
    }
}
