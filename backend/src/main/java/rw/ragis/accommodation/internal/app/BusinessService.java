package rw.ragis.accommodation.internal.app;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.internal.domain.Business;
import rw.ragis.accommodation.internal.domain.BusinessRepository;
import rw.ragis.accommodation.internal.domain.BusinessRepresentative;
import rw.ragis.accommodation.internal.domain.BusinessRepresentativeRepository;
import rw.ragis.accommodation.internal.domain.TinVerificationStatus;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.integration.TaxpayerLookupResult;
import rw.ragis.integration.TaxpayerRegistry;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.Institution;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.NotFoundException;

@Service
public class BusinessService {

    public record TinLookup(TaxpayerLookupResult result, boolean alreadyRegistered) {
    }

    public record RegisterBusiness(String tin, String legalName, String tradingName, String contactEmail,
                                   String contactPhone, String postalAddress) {
    }

    private final BusinessRepository businesses;
    private final BusinessRepresentativeRepository representatives;
    private final TaxpayerRegistry taxpayerRegistry;
    private final FacilityAccessPolicy policy;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;

    BusinessService(BusinessRepository businesses, BusinessRepresentativeRepository representatives,
                    TaxpayerRegistry taxpayerRegistry, FacilityAccessPolicy policy, CurrentUser currentUser,
                    AuditRecorder audit) {
        this.businesses = businesses;
        this.representatives = representatives;
        this.taxpayerRegistry = taxpayerRegistry;
        this.policy = policy;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional
    public TinLookup lookupTin(String tin) {
        TaxpayerLookupResult result = taxpayerRegistry.lookup(tin);
        audit.record(AuditEntry.success("TIN_LOOKUP_PERFORMED", "TAXPAYER", null, null,
                Map.of("status", result.status().name(), "source", result.source())));
        return new TinLookup(result, businesses.existsByTin(tin));
    }

    @Transactional
    public Business register(RegisterBusiness command) {
        RagisPrincipal actor = currentUser.get();
        if (businesses.existsByTin(command.tin())) {
            throw new ConflictException("business.tin-already-registered",
                    "A business with this TIN is already registered. Contact platform support to be added "
                            + "as a representative of that business.");
        }
        TaxpayerLookupResult lookup = taxpayerRegistry.lookup(command.tin());
        String legalName;
        String tradingName = blankToNull(command.tradingName());
        TinVerificationStatus tinStatus;
        String taxpayerStatus = null;
        switch (lookup.status()) {
            case FOUND -> {
                // Registry data takes precedence over what the applicant typed.
                legalName = lookup.record().legalName();
                tradingName = tradingName != null ? tradingName : lookup.record().tradingName();
                taxpayerStatus = lookup.record().taxpayerStatus();
                tinStatus = TinVerificationStatus.REGISTRY_MATCHED;
            }
            case NOT_FOUND, UNAVAILABLE -> {
                legalName = blankToNull(command.legalName());
                if (legalName == null) {
                    throw new BusinessRuleException("business.legal-name-required",
                            "The taxpayer registry did not confirm this TIN; enter the legal name manually.");
                }
                tinStatus = lookup.status() == TaxpayerLookupResult.Status.NOT_FOUND
                        ? TinVerificationStatus.NOT_FOUND_IN_REGISTRY : TinVerificationStatus.REGISTRY_UNAVAILABLE;
            }
            default -> throw new IllegalStateException("Unexpected lookup status");
        }
        Business business = businesses.save(new Business(command.tin(), legalName, tradingName, tinStatus,
                lookup.source(), taxpayerStatus, blankToNull(command.contactEmail()),
                blankToNull(command.contactPhone()), blankToNull(command.postalAddress()), actor.subject()));
        if (actor.isInstitution(Institution.HOTEL) && actor.hasRole(RagisRole.HOTEL_MANAGER)) {
            representatives.save(new BusinessRepresentative(business.getId(), actor.subject(), actor.subject()));
        }
        audit.record(AuditEntry.success("BUSINESS_REGISTERED", "BUSINESS", business.getId(), null,
                Map.of("tinVerificationStatus", tinStatus.name(), "registrySource", lookup.source())));
        return business;
    }

    @Transactional(readOnly = true)
    public Business get(UUID id) {
        RagisPrincipal actor = currentUser.get();
        Business business = businesses.findById(id).orElseThrow(() -> new NotFoundException("business"));
        Optional<Set<UUID>> visible = policy.visibleBusinessIds(actor);
        if (visible.isPresent() && !visible.get().contains(id)) {
            throw new NotFoundException("business");
        }
        return business;
    }

    @Transactional(readOnly = true)
    public Page<Business> search(String query, Pageable pageable) {
        Optional<Set<UUID>> visible = policy.visibleBusinessIds(currentUser.get());
        String like = query == null || query.isBlank() ? null : "%" + escapeLike(query.strip().toLowerCase(Locale.ROOT)) + "%";
        Specification<Business> spec = (root, q, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            visible.ifPresent(ids -> predicates.add(ids.isEmpty() ? cb.disjunction() : root.get("id").in(ids)));
            if (like != null) {
                predicates.add(cb.or(cb.like(cb.lower(root.get("legalName")), like, '\\'),
                        cb.like(cb.lower(root.get("tradingName")), like, '\\'),
                        cb.like(root.get("tin"), like, '\\')));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return businesses.findAll(spec, pageable);
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
