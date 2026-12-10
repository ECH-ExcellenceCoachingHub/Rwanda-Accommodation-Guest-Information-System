package rw.ragis.accommodation.internal.web;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import rw.ragis.accommodation.internal.app.ReferenceData;
import rw.ragis.accommodation.internal.domain.Business;
import rw.ragis.accommodation.internal.domain.BusinessRepository;
import rw.ragis.accommodation.internal.domain.Facility;
import rw.ragis.accommodation.internal.domain.FacilityLicense;
import rw.ragis.accommodation.internal.domain.FacilityStaff;
import rw.ragis.accommodation.internal.domain.FacilityStatusChange;
import rw.ragis.accommodation.internal.web.AccommodationDtos.AddressView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.BusinessSummary;
import rw.ragis.accommodation.internal.web.AccommodationDtos.BusinessView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.FacilityView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.LicenseView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.LocationView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.ManagerView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.StaffView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.StatusChangeView;

/** Maps registry entities to API views (resolving district, province and category names). */
@Component
class AccommodationViews {

    static final String SYNTHETIC_SOURCE_PREFIX = "MOCK_";
    private static final ZoneId RWANDA = ZoneId.of("Africa/Kigali");

    private final ReferenceData reference;
    private final BusinessRepository businesses;

    AccommodationViews(ReferenceData reference, BusinessRepository businesses) {
        this.reference = reference;
        this.businesses = businesses;
    }

    BusinessView business(Business b) {
        return new BusinessView(b.getId(), b.getTin(), b.getLegalName(), b.getTradingName(),
                b.getTinVerificationStatus().name(), b.getRegistrySource(),
                b.getRegistrySource().startsWith(SYNTHETIC_SOURCE_PREFIX), b.getRegistryTaxpayerStatus(),
                b.getRegistryCheckedAt(), b.getContactEmail(), b.getContactPhone(), b.getPostalAddress(),
                b.getCreatedAt(), b.getVersion());
    }

    FacilityView facility(Facility f) {
        Business b = businesses.findById(f.getBusinessId()).orElse(null);
        return facility(f, b);
    }

    /** Batch variant for pages: one query for all owning businesses. */
    Function<Facility, FacilityView> facilityMapper(Collection<Facility> page) {
        Map<UUID, Business> owners = businesses.findAllById(page.stream().map(Facility::getBusinessId).distinct().toList())
                .stream().collect(Collectors.toMap(Business::getId, Function.identity()));
        return f -> facility(f, owners.get(f.getBusinessId()));
    }

    private FacilityView facility(Facility f, Business b) {
        var district = reference.district(f.getDistrictCode()).orElse(null);
        AddressView address = new AddressView(f.getDistrictCode(), district == null ? null : district.name(),
                district == null ? null : district.provinceCode(), district == null ? null : district.provinceName(),
                f.getSector(), f.getCell(), f.getStreetAddress());
        LocationView location = f.getLatitude() == null ? null : new LocationView(f.getLatitude(), f.getLongitude());
        BusinessSummary owner = b == null ? null
                : new BusinessSummary(b.getId(), b.getTin(), b.getLegalName(), b.getTradingName());
        return new FacilityView(f.getId(), f.getFacilityCode(), f.getName(), f.getCategoryCode(),
                reference.categoryName(f.getCategoryCode()).orElse(null), f.getStatus(), owner, address, location,
                f.getDeclaredRoomCount(), f.getDeclaredBedCapacity(),
                new ManagerView(f.getManagerName(), f.getManagerPhone(), f.getManagerEmail()),
                f.getCreatedAt(), f.getUpdatedAt(), f.getVersion());
    }

    StatusChangeView statusChange(FacilityStatusChange c) {
        return new StatusChangeView(c.getId(), c.getFromStatus(), c.getToStatus(), c.getReason(), c.getChangedBy(),
                c.getChangedByInstitution(), c.getChangedAt());
    }

    LicenseView license(FacilityLicense l) {
        return new LicenseView(l.getId(), l.getLicenseType(), l.getLicenseNumber(), l.getIssuingAuthority(),
                l.getIssuedOn(), l.getExpiresOn(), l.getVerificationStatus(), l.getVerificationNote(),
                l.getSubmittedAt(), l.getVerifiedAt(), l.isValidOn(LocalDate.now(RWANDA)));
    }

    StaffView staff(FacilityStaff s) {
        return new StaffView(s.getId(), s.getUserSubject(), s.getDisplayName(), s.getFacilityRole(), s.isActive(),
                s.getGrantedAt(), s.getRevokedAt());
    }
}
