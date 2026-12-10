package rw.ragis.accommodation.internal.app;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.FacilityDirectory;
import rw.ragis.accommodation.internal.domain.Business;
import rw.ragis.accommodation.internal.domain.BusinessRepository;
import rw.ragis.accommodation.internal.domain.Facility;
import rw.ragis.accommodation.internal.domain.FacilityRepository;
import rw.ragis.accommodation.internal.domain.FacilityStatusChange;
import rw.ragis.accommodation.internal.domain.FacilityStatusChangeRepository;
import rw.ragis.accommodation.internal.domain.FacilityStatus;
import rw.ragis.security.RagisPrincipal;

@Component
class FacilityDirectoryAdapter implements FacilityDirectory {

    private final FacilityRepository facilities;
    private final ReferenceData reference;
    private final FacilityAccessPolicy policy;
    private final FacilityStatusChangeRepository statusChanges;
    private final BusinessRepository businesses;

    FacilityDirectoryAdapter(FacilityRepository facilities, ReferenceData reference, FacilityAccessPolicy policy,
                             FacilityStatusChangeRepository statusChanges, BusinessRepository businesses) {
        this.statusChanges = statusChanges;
        this.businesses = businesses;
        this.facilities = facilities;
        this.reference = reference;
        this.policy = policy;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicFacility> publicInfo(UUID facilityId) {
        return facilities.findById(facilityId).map(f -> new PublicFacility(f.getId(), f.getFacilityCode(), f.getName(),
                reference.district(f.getDistrictCode()).map(ReferenceData.DistrictInfo::name).orElse(null),
                f.getStatus() == FacilityStatus.ACTIVE));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RegistryFacility> visibleTo(RagisPrincipal principal) {
        List<Facility> found = switch (policy.scopeFor(principal)) {
            case FacilityAccessPolicy.Scope.All all -> facilities.findAll();
            case FacilityAccessPolicy.Scope.Nothing nothing -> List.of();
            case FacilityAccessPolicy.Scope.Facilities f -> facilities.findAllById(f.ids());
            case FacilityAccessPolicy.Scope.Districts d -> facilities.findAll((root, query, cb) ->
                    d.codes().isEmpty() ? cb.disjunction() : root.get("districtCode").in(d.codes()));
        };
        Map<UUID, Instant> activeSince = activeSince(found);
        Map<UUID, Business> owners = owners(found);
        return found.stream().map(f -> registry(f, activeSince.get(f.getId()), owners.get(f.getBusinessId())))
                .sorted(Comparator.comparing(RegistryFacility::name)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RegistryFacility> visible(RagisPrincipal principal, UUID facilityId) {
        return facilities.findById(facilityId).filter(f -> policy.canView(principal, f))
                .map(f -> registry(f, activeSince(List.of(f)).get(f.getId()), owners(List.of(f)).get(f.getBusinessId())));
    }

    /** Start of the current ACTIVE period per active facility (latest change to ACTIVE). */
    private Map<UUID, Instant> activeSince(List<Facility> list) {
        List<UUID> active = list.stream().filter(f -> f.getStatus() == FacilityStatus.ACTIVE).map(Facility::getId).toList();
        Map<UUID, Instant> result = new HashMap<>();
        if (active.isEmpty()) {
            return result;
        }
        for (FacilityStatusChange c : statusChanges.findByFacilityIdInAndToStatus(active, FacilityStatus.ACTIVE)) {
            result.merge(c.getFacilityId(), c.getChangedAt(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return result;
    }

    private Map<UUID, Business> owners(List<Facility> list) {
        Map<UUID, Business> result = new HashMap<>();
        businesses.findAllById(list.stream().map(Facility::getBusinessId).distinct().toList())
                .forEach(b -> result.put(b.getId(), b));
        return result;
    }

    private RegistryFacility registry(Facility f, Instant activeSince, Business owner) {
        Optional<ReferenceData.DistrictInfo> d = reference.district(f.getDistrictCode());
        return new RegistryFacility(f.getId(), f.getFacilityCode(), f.getName(), f.getBusinessId(),
                owner == null ? null : owner.getTin(), owner == null ? null : owner.getLegalName(), f.getCategoryCode(),
                f.getDistrictCode(), d.map(ReferenceData.DistrictInfo::name).orElse(null),
                d.map(ReferenceData.DistrictInfo::provinceName).orElse(null), f.getStatus().name(),
                f.getDeclaredRoomCount(), f.getDeclaredBedCapacity(), activeSince);
    }
}
