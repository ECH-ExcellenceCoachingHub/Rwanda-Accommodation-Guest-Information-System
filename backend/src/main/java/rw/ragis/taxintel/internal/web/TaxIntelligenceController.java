package rw.ragis.taxintel.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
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
import rw.ragis.integration.TaxDeclarationSource.DeclarationResult;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.taxintel.internal.app.TaxIntelligenceService;
import rw.ragis.taxintel.internal.app.TaxIntelligenceService.BusinessMonth;
import rw.ragis.taxintel.internal.app.TaxIntelligenceService.ReviewDetails;
import rw.ragis.taxintel.internal.domain.TaxReview;

/** Tax intelligence for RRA: side-by-side figures, indicators and the human review workflow. */
@RestController
@RequestMapping("/api/v1/tax-intelligence")
@Tag(name = "Tax intelligence (RRA)")
@PreAuthorize("hasAnyRole('RRA_ANALYST', 'RRA_SUPERVISOR')")
class TaxIntelligenceController {

    record DeclarationView(String status, String source, boolean illustrative, Long declaredRoomNights,
                           BigDecimal declaredAccommodationTurnover, String currency, LocalDate filedOn) {
    }

    record IndicatorView(String code, String explanation, boolean suggestsReview) {
    }

    /** Each figure keeps its source: derived (stay records), reported (daily reports), declared (RRA). */
    record BusinessMonthView(UUID businessId, String tin, String businessName, int facilities, String period,
                             boolean partial, long derivedRoomNights, long reportedRoomNights, int reportedDays,
                             int expectedDays, int reportingCoveragePct, DeclarationView declaration,
                             long reportedMinusDerived, Long declaredMinusReported, List<IndicatorView> indicators,
                             boolean reviewSuggested, UUID activeReviewId) {
    }

    record OpenReviewRequest(@NotNull UUID businessId, @NotBlank @Pattern(regexp = "^[0-9]{4}-(0[1-9]|1[0-2])$") String period) {
    }

    record NoteRequest(@NotBlank @Size(min = 3, max = 2000) String body) {
    }

    record OutcomeRequest(@NotNull Long version, @NotNull TaxReview.Outcome outcome,
                          @NotBlank @Size(min = 3, max = 2000) String text) {
    }

    record ReviewView(UUID id, Long version, String reference, UUID businessId, String period, List<String> indicators,
                      long derivedRoomNights, long reportedRoomNights, int reportingCoveragePct, Long declaredRoomNights,
                      String declarationSource, String status, String proposedOutcome, String outcome, Instant openedAt,
                      Instant proposedAt, Instant closedAt) {
    }

    record ReviewNoteView(String kind, String body, String author, Instant createdAt) {
    }

    record ReviewDetailView(ReviewView review, String tin, String businessName, List<ReviewNoteView> notes,
                            boolean canPropose, boolean canDecide) {
    }

    private final TaxIntelligenceService service;

    TaxIntelligenceController(TaxIntelligenceService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    @Operation(summary = "Per business: derived, reported and declared room-nights, differences and indicators")
    List<BusinessMonthView> overview(@RequestParam String month) {
        return service.overview(month(month)).stream().map(TaxIntelligenceController::view).toList();
    }

    @GetMapping("/businesses/{businessId}/trend")
    List<BusinessMonthView> trend(@PathVariable UUID businessId, @RequestParam(defaultValue = "6") int months) {
        return service.trend(businessId, months).stream().map(TaxIntelligenceController::view).toList();
    }

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Open a human review of a business-month (snapshots the figures)")
    ReviewView open(@Valid @RequestBody OpenReviewRequest in) {
        return view(service.openReview(in.businessId(), month(in.period())));
    }

    @GetMapping("/reviews")
    List<ReviewView> reviews(@RequestParam(defaultValue = "false") boolean closed) {
        return (closed ? service.closedReviews() : service.openReviews()).stream().map(TaxIntelligenceController::view).toList();
    }

    @GetMapping("/reviews/{id}")
    ReviewDetailView review(@PathVariable UUID id) {
        return detail(service.review(id));
    }

    @PostMapping("/reviews/{id}/notes")
    ReviewDetailView note(@PathVariable UUID id, @Valid @RequestBody NoteRequest in) {
        service.addNote(id, in.body());
        return detail(service.review(id));
    }

    @PostMapping("/reviews/{id}/proposal")
    @Operation(summary = "Propose an outcome with justification")
    ReviewDetailView propose(@PathVariable UUID id, @Valid @RequestBody OutcomeRequest in) {
        service.propose(id, in.version(), in.outcome(), in.text());
        return detail(service.review(id));
    }

    @PostMapping("/reviews/{id}/decision")
    @Operation(summary = "Confirm the outcome (RRA supervisor, not the proposer): the verified finding")
    ReviewDetailView decide(@PathVariable UUID id, @Valid @RequestBody OutcomeRequest in) {
        service.decide(id, in.version(), in.outcome(), in.text());
        return detail(service.review(id));
    }

    private static YearMonth month(String value) {
        try {
            return YearMonth.parse(value);
        } catch (RuntimeException e) {
            throw new FieldValidationException("month", "Use the format YYYY-MM.");
        }
    }

    private static BusinessMonthView view(BusinessMonth m) {
        DeclarationResult d = m.declaration();
        var dec = d.declaration();
        return new BusinessMonthView(m.businessId(), m.tin(), m.businessName(), m.facilities().size(), m.period().toString(),
                m.partial(), m.derivedRoomNights(), m.reportedRoomNights(), m.reportedDays(), m.expectedDays(),
                m.coveragePct(), new DeclarationView(d.status().name(), d.source(), d.illustrative(),
                dec == null ? null : dec.declaredRoomNights(), dec == null ? null : dec.declaredAccommodationTurnover(),
                dec == null ? null : dec.currency(), dec == null ? null : dec.filedOn()),
                m.reportedMinusDerived(), m.declaredMinusReported(),
                m.indicators().stream().map(i -> new IndicatorView(i.name(), i.explanation, i.suggestsReview)).toList(),
                m.reviewSuggested(), m.activeReviewId());
    }

    private static ReviewView view(TaxReview r) {
        return new ReviewView(r.getId(), r.getVersion(), r.getReference(), r.getBusinessId(), r.getPeriod(),
                r.getIndicators().isBlank() ? List.of() : List.of(r.getIndicators().split(",")), r.getDerivedRoomNights(),
                r.getReportedRoomNights(), r.getReportingCoveragePct(), r.getDeclaredRoomNights(), r.getDeclarationSource(),
                r.getStatus().name(), r.getProposedOutcome() == null ? null : r.getProposedOutcome().name(),
                r.getOutcome() == null ? null : r.getOutcome().name(), r.getOpenedAt(), r.getProposedAt(), r.getClosedAt());
    }

    private static ReviewDetailView detail(ReviewDetails d) {
        return new ReviewDetailView(view(d.review()), d.tin(), d.businessName(), d.notes().stream()
                .map(n -> new ReviewNoteView(n.getKind(), n.getBody(), n.getAuthorUsername(), n.getCreatedAt())).toList(),
                d.canPropose(), d.canDecide());
    }
}
