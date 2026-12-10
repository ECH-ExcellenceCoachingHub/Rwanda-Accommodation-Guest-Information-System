package rw.ragis.accommodation.internal.app;

import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.internal.domain.BusinessRepository;
import rw.ragis.accommodation.internal.domain.Facility;
import rw.ragis.accommodation.internal.domain.Facility.FacilityProfile;
import rw.ragis.accommodation.internal.domain.FacilityLicenseRepository;
import rw.ragis.accommodation.internal.domain.FacilityRepository;
import rw.ragis.accommodation.internal.domain.FacilityRole;
import rw.ragis.accommodation.internal.domain.FacilityStaff;
import rw.ragis.accommodation.internal.domain.FacilityStaffRepository;
import rw.ragis.accommodation.internal.domain.FacilityStatus;
import rw.ragis.accommodation.internal.domain.FacilityStatusChange;
import rw.ragis.accommodation.internal.domain.FacilityStatusChangeRepository;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.Institution;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;

/** Facility registration, profile maintenance, lifecycle transitions and registry search. */
@Service
public class FacilityService {

    static final ZoneId RWANDA = ZoneId.of("Africa/Kigali");

    public record SearchFilter(String query, String districtCode, String provinceCode, FacilityStatus status,
                               String categoryCode, UUID businessId) {
    }

    private final FacilityRepository facilities;
    private final BusinessRepository businesses;
    private final FacilityStatusChangeRepository history;
    private final FacilityLicenseRepository licenses;
    private final FacilityStaffRepository staff;
    private final FacilityAccessPolicy policy;
    private final ReferenceData reference;
    private final AccommodationProperties properties;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;

    FacilityService(FacilityRepository facilities, BusinessRepository businesses, FacilityStatusChangeRepository history,
                    FacilityLicenseRepository licenses, FacilityStaffRepository staff, FacilityAccessPolicy policy,
                    ReferenceData reference, AccommodationProperties properties, CurrentUser currentUser,
                    AuditRecorder audit) {
        this.facilities = facilities;
        this.businesses = businesses;
        this.history = history;
        this.licenses = licenses;
        this.staff = staff;
        this.policy = policy;
        this.reference = reference;
        this.properties = properties;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional
    public Facility register(UUID businessId, FacilityProfile profile) {
        RagisPrincipal actor = currentUser.get();
        if (!businesses.existsById(businessId) || !policy.canActForBusiness(actor, businessId)) {
            throw new NotFoundException("business");
        }
        validateProfile(profile);
        String code = "RGF-%07d".formatted(facilities.nextFacilityNumber());
        Facility facility = facilities.save(new Facility(code, businessId, profile, actor.subject()));
        history.save(new FacilityStatusChange(facility.getId(), null, FacilityStatus.PENDING_VERIFICATION,
                "Facility registered", actor.subject(), institution(actor)));
        if (actor.isInstitution(Institution.HOTEL) && actor.hasRole(RagisRole.HOTEL_MANAGER)) {
            staff.save(new FacilityStaff(facility.getId(), actor.subject(), displayName(actor),
                    FacilityRole.FACILITY_MANAGER, actor.subject()));
        }
        audit.record(AuditEntry.success("FACILITY_REGISTERED", "FACILITY", facility.getId(), facility.getId(),
                Map.of("businessId", businessId.toString(), "districtCode", profile.districtCode(),
                        "categoryCode", profile.categoryCode())));
        return facility;
    }

    /** Loads a facility the caller may view; out-of-scope facilities are indistinguishable from missing. */
    @Transactional
    public Facility getVisible(UUID id) {
        RagisPrincipal actor = currentUser.get();
        Facility facility = facilities.findById(id).orElseThrow(() -> new NotFoundException("facility"));
        if (!policy.canView(actor, facility)) {
            audit.recordIndependently(AuditEntry.denied("FACILITY_VIEWED", "FACILITY", id, id));
            throw new NotFoundException("facility");
        }
        return facility;
    }

    @Transactional
    public Facility view(UUID id) {
        Facility facility = getVisible(id);
        audit.record(AuditEntry.success("FACILITY_VIEWED", "FACILITY", id, id, Map.of()));
        return facility;
    }

    @Transactional
    public Page<Facility> search(SearchFilter filter, Pageable pageable) {
        RagisPrincipal actor = currentUser.get();
        FacilityAccessPolicy.Scope scope = policy.scopeFor(actor);
        String like = filter.query() == null || filter.query().isBlank() ? null
                : "%" + BusinessService.escapeLike(filter.query().strip().toLowerCase(Locale.ROOT)) + "%";
        List<String> provinceDistricts = filter.provinceCode() == null ? null : reference.allDistricts().stream()
                .filter(d -> d.provinceCode().equals(filter.provinceCode()))
                .map(ReferenceData.DistrictInfo::code).toList();

        Specification<Facility> spec = (root, q, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(scopePredicate(scope, root, cb));
            if (like != null) {
                p.add(cb.or(cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(root.get("facilityCode")), like, '\\')));
            }
            if (filter.districtCode() != null) {
                p.add(cb.equal(root.get("districtCode"), filter.districtCode()));
            }
            if (provinceDistricts != null) {
                p.add(provinceDistricts.isEmpty() ? cb.disjunction() : root.get("districtCode").in(provinceDistricts));
            }
            if (filter.status() != null) {
                p.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.categoryCode() != null) {
                p.add(cb.equal(root.get("categoryCode"), filter.categoryCode()));
            }
            if (filter.businessId() != null) {
                p.add(cb.equal(root.get("businessId"), filter.businessId()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        Page<Facility> page = facilities.findAll(spec, pageable);
        if (!actor.isInstitution(Institution.HOTEL)) {
            // Institutional registry searches are audited (filter names only, no values).
            List<String> used = new ArrayList<>();
            if (like != null) used.add("query");
            if (filter.districtCode() != null) used.add("districtCode");
            if (filter.provinceCode() != null) used.add("provinceCode");
            if (filter.status() != null) used.add("status");
            if (filter.categoryCode() != null) used.add("categoryCode");
            if (filter.businessId() != null) used.add("businessId");
            audit.record(AuditEntry.success("FACILITY_SEARCHED", "FACILITY", null, null,
                    Map.of("filters", used, "resultCount", page.getNumberOfElements())));
        }
        return page;
    }

    /** Facility counts per status within the caller's access scope (dashboards). */
    @Transactional
    public Map<FacilityStatus, Long> statusCounts() {
        RagisPrincipal actor = currentUser.get();
        FacilityAccessPolicy.Scope scope = policy.scopeFor(actor);
        Map<FacilityStatus, Long> counts = new java.util.EnumMap<>(FacilityStatus.class);
        for (FacilityStatus status : FacilityStatus.values()) {
            Specification<Facility> spec = (root, q, cb) -> cb.and(scopePredicate(scope, root, cb),
                    cb.equal(root.get("status"), status));
            counts.put(status, facilities.count(spec));
        }
        if (!actor.isInstitution(Institution.HOTEL)) {
            audit.record(AuditEntry.success("FACILITY_STATISTICS_VIEWED", "FACILITY", null, null, Map.of()));
        }
        return counts;
    }

    private static Predicate scopePredicate(FacilityAccessPolicy.Scope scope,
                                            jakarta.persistence.criteria.Root<Facility> root,
                                            jakarta.persistence.criteria.CriteriaBuilder cb) {
        return switch (scope) {
            case FacilityAccessPolicy.Scope.All all -> cb.conjunction();
            case FacilityAccessPolicy.Scope.Nothing nothing -> cb.disjunction();
            case FacilityAccessPolicy.Scope.Facilities f ->
                    f.ids().isEmpty() ? cb.disjunction() : root.get("id").in(f.ids());
            case FacilityAccessPolicy.Scope.Districts d ->
                    d.codes().isEmpty() ? cb.disjunction() : root.get("districtCode").in(d.codes());
        };
    }

    @Transactional
    public Facility updateProfile(UUID id, long expectedVersion, FacilityProfile profile) {
        RagisPrincipal actor = currentUser.get();
        Facility facility = getVisible(id);
        if (!policy.isFacilityManager(actor, id)) {
            throw new ForbiddenException("facility.not-manager", "Only the facility manager may edit this facility.");
        }
        if (!Objects.equals(facility.getVersion(), expectedVersion)) {
            throw new ConflictException("request.stale-version",
                    "The facility was changed by someone else. Reload it and try again.");
        }
        validateProfile(profile);
        facility.updateProfile(profile, actor.subject());
        audit.record(AuditEntry.success("FACILITY_UPDATED", "FACILITY", id, id, Map.of()));
        return facility;
    }

    @Transactional
    public Facility transition(UUID id, FacilityStatus target, String reason) {
        RagisPrincipal actor = currentUser.get();
        Facility facility = getVisible(id);
        boolean allowed = FacilityStatus.isVerifierTransition(target)
                ? policy.canVerify(actor, facility)
                : policy.isFacilityManager(actor, id); // resubmission after rejection
        if (!allowed) {
            audit.recordIndependently(AuditEntry.denied("FACILITY_STATUS_CHANGED", "FACILITY", id, id));
            throw new ForbiddenException("facility.transition-not-permitted",
                    "You are not permitted to move this facility to " + target + ".");
        }
        if (target == FacilityStatus.ACTIVE && properties.activationRequiresVerifiedLicense()) {
            LocalDate today = LocalDate.now(RWANDA);
            boolean hasValidLicense = licenses.findByFacilityIdOrderBySubmittedAtDesc(id).stream()
                    .anyMatch(l -> l.isValidOn(today));
            if (!hasValidLicense) {
                throw new BusinessRuleException("facility.no-valid-license",
                        "A facility can only be activated with a verified, unexpired operating licence.");
            }
        }
        FacilityStatus previous = facility.transitionTo(target, actor.subject());
        history.save(new FacilityStatusChange(id, previous, target, reason, actor.subject(), institution(actor)));
        audit.record(AuditEntry.success("FACILITY_STATUS_CHANGED", "FACILITY", id, id,
                Map.of("from", previous.name(), "to", target.name())));
        return facility;
    }

    @Transactional
    public List<FacilityStatusChange> history(UUID id) {
        getVisible(id);
        return history.findByFacilityIdOrderByChangedAtAsc(id);
    }

    private void validateProfile(FacilityProfile profile) {
        if (reference.activeCategory(profile.categoryCode()).isEmpty()) {
            throw new BusinessRuleException("facility.unknown-category", "Unknown or inactive facility category.");
        }
        if (reference.district(profile.districtCode()).isEmpty()) {
            throw new BusinessRuleException("facility.unknown-district", "Unknown district code.");
        }
        BigDecimal lat = profile.latitude();
        BigDecimal lon = profile.longitude();
        if ((lat == null) != (lon == null)) {
            throw new BusinessRuleException("facility.incomplete-coordinates",
                    "Provide both latitude and longitude, or neither.");
        }
        if (lat != null && !properties.bounds().contains(lat, lon)) {
            throw new BusinessRuleException("facility.coordinates-out-of-bounds",
                    "The coordinates are outside Rwanda.");
        }
        if (profile.declaredBedCapacity() < profile.declaredRoomCount()) {
            throw new BusinessRuleException("facility.invalid-capacity",
                    "Bed capacity cannot be lower than the number of rooms.");
        }
    }

    static String institution(RagisPrincipal actor) {
        return actor.institution() == null ? null : actor.institution().name();
    }

    static String displayName(RagisPrincipal actor) {
        return actor.username() == null ? actor.subject() : actor.username();
    }
}
