package rw.ragis.accommodation.internal.app;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import rw.ragis.accommodation.internal.domain.District;
import rw.ragis.accommodation.internal.domain.DistrictRepository;
import rw.ragis.accommodation.internal.domain.FacilityCategory;
import rw.ragis.accommodation.internal.domain.FacilityCategoryRepository;
import rw.ragis.accommodation.internal.domain.Province;
import rw.ragis.accommodation.internal.domain.ProvinceRepository;
import rw.ragis.security.Jurisdiction;

/**
 * Administrative units and facility categories. Provinces and districts change only by migration,
 * so they are loaded once; categories are read live because administrators may deactivate them.
 */
@Component
public class ReferenceData {

    private static final Logger log = LoggerFactory.getLogger(ReferenceData.class);

    public record DistrictInfo(String code, String name, String provinceCode, String provinceName) {
    }

    private final DistrictRepository districts;
    private final ProvinceRepository provinces;
    private final FacilityCategoryRepository categories;
    private volatile Map<String, DistrictInfo> byCode;

    ReferenceData(DistrictRepository districts, ProvinceRepository provinces, FacilityCategoryRepository categories) {
        this.districts = districts;
        this.provinces = provinces;
        this.categories = categories;
    }

    public Optional<DistrictInfo> district(String code) {
        return Optional.ofNullable(code == null ? null : districtMap().get(code));
    }

    public List<DistrictInfo> allDistricts() {
        return districtMap().values().stream()
                .sorted((a, b) -> a.code().compareTo(b.code())).toList();
    }

    public List<FacilityCategory> activeCategories() {
        return categories.findByActiveTrueOrderByDisplayOrder();
    }

    public Optional<FacilityCategory> activeCategory(String code) {
        return code == null ? Optional.empty() : categories.findById(code).filter(FacilityCategory::isActive);
    }

    public Optional<String> categoryName(String code) {
        return code == null ? Optional.empty() : categories.findById(code).map(FacilityCategory::getName);
    }

    /**
     * District codes inside a jurisdiction: empty Optional means "all of Rwanda"; an empty set means
     * nothing (unknown or missing names fail closed).
     */
    public Optional<Set<String>> districtCodesIn(Jurisdiction jurisdiction) {
        if (jurisdiction.isNational()) {
            return Optional.empty();
        }
        Set<String> codes = districtMap().values().stream()
                .filter(d -> jurisdiction.covers(d.provinceName(), d.name()))
                .map(DistrictInfo::code).collect(Collectors.toUnmodifiableSet());
        if (codes.isEmpty() && !jurisdiction.isEmpty()) {
            log.warn("Jurisdiction claim does not match any district; access denied (fail closed)");
        }
        return Optional.of(codes);
    }

    private Map<String, DistrictInfo> districtMap() {
        Map<String, DistrictInfo> map = byCode;
        if (map == null) {
            Map<String, String> provinceNames = provinces.findAll().stream()
                    .collect(Collectors.toMap(Province::getCode, Province::getName));
            map = districts.findAll().stream()
                    .map((District d) -> new DistrictInfo(d.getCode(), d.getName(), d.getProvinceCode(),
                            provinceNames.get(d.getProvinceCode())))
                    .collect(Collectors.toUnmodifiableMap(DistrictInfo::code, Function.identity()));
            byCode = map;
        }
        return map;
    }
}
