package rw.ragis.exchange.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.accommodation.FacilityDirectory.RegistryFacility;
import rw.ragis.exchange.internal.app.InformationRequestService;
import rw.ragis.exchange.internal.app.InformationRequestService.Delivery;
import rw.ragis.exchange.internal.app.InformationRequestService.Details;
import rw.ragis.exchange.internal.app.InformationRequestService.NewRequest;
import rw.ragis.exchange.internal.domain.InformationRequest;
import rw.ragis.exchange.internal.domain.RequestCategory;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.shared.web.PageResponse;
import rw.ragis.shared.web.SortPolicy;

/** Institutional information requests: submit, review, deliver, audit. */
@RestController
@RequestMapping("/api/v1/information-requests")
@Tag(name = "Information exchange")
@PreAuthorize("hasAnyRole('RNP_OFFICER', 'RNP_SUPERVISOR', 'RRA_ANALYST', 'RRA_SUPERVISOR', 'SECURITY_AUDITOR')")
class InformationRequestController {

    private static final SortPolicy SORT = new SortPolicy(Map.of("submittedAt", "submittedAt"),
            Sort.by(Sort.Direction.DESC, "submittedAt"));

    record CreateInformationRequest(@NotNull RequestCategory category,
                                    @NotBlank @Size(min = 20, max = 2000) String purpose,
                                    @NotBlank @Size(min = 3, max = 300) String legalBasis,
                                    @NotNull LocalDate periodFrom, @NotNull LocalDate periodTo,
                                    IdentityDocumentType documentType,
                                    @Size(min = 3, max = 3) String issuingCountry,
                                    @Size(max = 40) String documentNumber,
                                    UUID facilityId) {

        @Override
        public String toString() {
            return "CreateInformationRequest[" + category + "]";
        }
    }

    record DecisionRequest(@NotNull Long version, @NotNull Boolean approve, @Size(max = 1000) String note) {
    }

    record WithdrawRequest(@NotNull Long version) {
    }

    record FacilitySummaryView(UUID id, String facilityCode, String name, String districtName) {
    }

    record InformationRequestView(UUID id, Long version, String reference, RequestCategory category, String status,
                                  String requesterUsername, String requesterInstitution, String purpose,
                                  String legalBasis, String subjectDocumentType, String subjectIssuingCountry,
                                  String subjectDocumentMasked, UUID subjectFacilityId, LocalDate periodFrom,
                                  LocalDate periodTo, Instant submittedAt, Instant reviewDeadline, Instant decidedAt,
                                  Instant validUntil) {
    }

    record DecisionView(String decision, String note, String decidedBy, Instant decidedAt) {
    }

    record AccessView(String accessedBy, Instant accessedAt, int recordsReturned) {
    }

    record InformationRequestDetailView(InformationRequestView request, FacilitySummaryView facility,
                                        List<DecisionView> decisions, List<AccessView> accessLog, boolean canReview,
                                        boolean canWithdraw, boolean canAccessData) {
    }

    record DeliveredGuestView(String displayName, String documentType, String issuingCountry,
                              String documentNumberMasked, String nationality, String verificationStatus) {
    }

    record DeliveredStayView(UUID stayId, FacilitySummaryView facility, String status, String purpose,
                             Instant checkedInAt, Instant checkedOutAt, LocalDate expectedCheckOutDate,
                             List<String> roomNumbers, long roomNights, String guestNationality) {
    }

    record DeliveryView(String reference, RequestCategory category, Instant validUntil, DeliveredGuestView guest,
                        List<DeliveredStayView> stays) {
    }

    private final InformationRequestService service;

    InformationRequestController(InformationRequestService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a request stating purpose, legal basis, subject and period")
    InformationRequestView create(@Valid @RequestBody CreateInformationRequest in) {
        return view(service.submit(new NewRequest(in.category(), in.purpose(), in.legalBasis(), in.periodFrom(),
                in.periodTo(), in.documentType(), in.issuingCountry(), in.documentNumber(), in.facilityId())));
    }

    @GetMapping("/mine")
    PageResponse<InformationRequestView> mine(@ParameterObject Pageable pageable) {
        return PageResponse.of(service.mine(SORT.apply(pageable)), InformationRequestController::view);
    }

    @GetMapping("/review-queue")
    @Operation(summary = "Requests the caller may decide (never their own)")
    List<InformationRequestView> queue() {
        return service.reviewQueue().stream().map(InformationRequestController::view).toList();
    }

    @GetMapping
    @Operation(summary = "All requests, metadata only (security auditors)")
    PageResponse<InformationRequestView> all(@ParameterObject Pageable pageable) {
        return PageResponse.of(service.all(SORT.apply(pageable)), InformationRequestController::view);
    }

    @GetMapping("/{id}")
    InformationRequestDetailView get(@PathVariable UUID id) {
        return detail(service.details(id));
    }

    @PostMapping("/{id}/decision")
    @Operation(summary = "Approve or reject (authorised reviewer; a rejection needs a reason)")
    InformationRequestDetailView decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest in) {
        service.decide(id, in.version(), in.approve(), in.note());
        return detail(service.details(id));
    }

    @PostMapping("/{id}/withdraw")
    InformationRequestDetailView withdraw(@PathVariable UUID id, @Valid @RequestBody WithdrawRequest in) {
        service.withdraw(id, in.version());
        return detail(service.details(id));
    }

    @GetMapping("/{id}/data")
    @Operation(summary = "The approved data (requester only, until expiry); every access is logged")
    DeliveryView data(@PathVariable UUID id) {
        Delivery d = service.deliver(id);
        var g = d.guest();
        return new DeliveryView(d.request().getReference(), d.request().getCategory(), d.request().getValidUntil(),
                g == null ? null : new DeliveredGuestView(g.displayName(), g.documentType(), g.issuingCountry(),
                        g.documentNumberMasked(), g.nationality(), g.verificationStatus()),
                d.stays().stream().map(s -> new DeliveredStayView(s.stay().stayId(), facility(s.facility()),
                        s.stay().status(), s.stay().purpose(), s.stay().checkedInAt(), s.stay().checkedOutAt(),
                        s.stay().expectedCheckOutDate(), s.stay().roomNumbers(), s.stay().roomNights(),
                        s.guestNationality())).toList());
    }

    private static InformationRequestDetailView detail(Details d) {
        return new InformationRequestDetailView(view(d.request(), d.effectiveStatus()), facility(d.facility()),
                d.decisions().stream().map(x -> new DecisionView(x.getDecision(), x.getNote(), x.getDecidedByUsername(),
                        x.getDecidedAt())).toList(),
                d.accessLog().stream().map(a -> new AccessView(a.getAccessedByUsername(), a.getAccessedAt(),
                        a.getRecordsReturned())).toList(),
                d.canReview(), d.canWithdraw(), d.canAccessData());
    }

    private static FacilitySummaryView facility(RegistryFacility f) {
        return f == null ? null : new FacilitySummaryView(f.id(), f.facilityCode(), f.name(), f.districtName());
    }

    private static InformationRequestView view(InformationRequest r) {
        return view(r, r.effectiveStatus(Instant.now()));
    }

    private static InformationRequestView view(InformationRequest r, String status) {
        return new InformationRequestView(r.getId(), r.getVersion(), r.getReference(), r.getCategory(), status,
                r.getRequesterUsername(), r.getRequesterInstitution(), r.getPurpose(), r.getLegalBasis(),
                r.getSubjectDocumentType(), r.getSubjectIssuingCountry(),
                r.getSubjectDocumentLast4() == null ? null : "••••" + r.getSubjectDocumentLast4(), r.getSubjectFacilityId(),
                r.getPeriodFrom(), r.getPeriodTo(), r.getSubmittedAt(), r.getReviewDeadline(), r.getDecidedAt(),
                r.getValidUntil());
    }
}
