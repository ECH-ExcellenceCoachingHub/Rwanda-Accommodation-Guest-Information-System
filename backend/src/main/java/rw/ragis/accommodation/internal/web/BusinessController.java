package rw.ragis.accommodation.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.accommodation.internal.app.BusinessService;
import rw.ragis.accommodation.internal.web.AccommodationDtos.BusinessView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.RegisterBusinessRequest;
import rw.ragis.accommodation.internal.web.AccommodationDtos.TaxpayerView;
import rw.ragis.accommodation.internal.web.AccommodationDtos.TinLookupResponse;
import rw.ragis.integration.TaxpayerLookupResult;
import rw.ragis.shared.web.PageResponse;
import rw.ragis.shared.web.SortPolicy;

@RestController
@RequestMapping("/api/v1/businesses")
@Tag(name = "Accommodation registry - businesses")
class BusinessController {

    private static final SortPolicy SORT = new SortPolicy(
            Map.of("legalName", "legalName", "createdAt", "createdAt"), Sort.by("legalName"));
    private static final String LICENSING_NOTICE =
            "A taxpayer registry match confirms the taxpayer record only. It is not evidence that an "
                    + "accommodation facility is licensed.";

    private final BusinessService service;
    private final AccommodationViews views;

    BusinessController(BusinessService service, AccommodationViews views) {
        this.service = service;
        this.views = views;
    }

    @GetMapping("/tin-lookup")
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'PLATFORM_ADMIN')")
    @Operation(summary = "Look up a TIN in the taxpayer registry (result is labelled with its data source)")
    TinLookupResponse lookup(@RequestParam @Pattern(regexp = AccommodationDtos.TIN_PATTERN) String tin) {
        BusinessService.TinLookup lookup = service.lookupTin(tin);
        TaxpayerLookupResult r = lookup.result();
        TaxpayerView taxpayer = r.record() == null ? null : new TaxpayerView(r.record().tin(), r.record().legalName(),
                r.record().tradingName(), r.record().taxpayerStatus(), r.record().registeredOn());
        return new TinLookupResponse(r.status().name(), r.source(),
                r.source().startsWith(AccommodationViews.SYNTHETIC_SOURCE_PREFIX), taxpayer,
                lookup.alreadyRegistered(), LICENSING_NOTICE);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'PLATFORM_ADMIN')")
    @Operation(summary = "Register a business (taxpayer); registry data takes precedence over typed values")
    BusinessView register(@Valid @RequestBody RegisterBusinessRequest request) {
        return views.business(service.register(new BusinessService.RegisterBusiness(request.tin(),
                request.legalName(), request.tradingName(), request.contactEmail(), request.contactPhone(),
                request.postalAddress())));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'RRA_ANALYST', 'RRA_SUPERVISOR', 'PLATFORM_ADMIN')")
    BusinessView get(@PathVariable UUID id) {
        return views.business(service.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'RRA_ANALYST', 'RRA_SUPERVISOR', 'PLATFORM_ADMIN')")
    @Operation(summary = "Search businesses visible to the caller")
    PageResponse<BusinessView> search(@RequestParam(required = false) String q, @ParameterObject Pageable pageable) {
        return PageResponse.of(service.search(q, SORT.apply(pageable)), views::business);
    }
}
