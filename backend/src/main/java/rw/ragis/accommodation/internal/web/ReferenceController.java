package rw.ragis.accommodation.internal.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.accommodation.internal.app.ReferenceData;
import rw.ragis.accommodation.internal.web.AccommodationDtos.CategoryView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.DistrictView;

/** Non-sensitive reference data used by registration forms. */
@RestController
@RequestMapping("/api/v1/reference")
@Tag(name = "Reference data")
class ReferenceController {

    private final ReferenceData reference;

    ReferenceController(ReferenceData reference) {
        this.reference = reference;
    }

    @GetMapping("/districts")
    List<DistrictView> districts() {
        return reference.allDistricts().stream()
                .map(d -> new DistrictView(d.code(), d.name(), d.provinceCode(), d.provinceName())).toList();
    }

    @GetMapping("/facility-categories")
    List<CategoryView> categories() {
        return reference.activeCategories().stream()
                .map(c -> new CategoryView(c.getCode(), c.getName(), c.getDescription())).toList();
    }
}
