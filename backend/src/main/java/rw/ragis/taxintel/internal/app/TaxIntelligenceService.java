package rw.ragis.taxintel.internal.app;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.FacilityDirectory;
import rw.ragis.accommodation.FacilityDirectory.RegistryFacility;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.hotelops.StayStatistics;
import rw.ragis.integration.TaxDeclarationSource;
import rw.ragis.integration.TaxDeclarationSource.DeclarationResult;
import rw.ragis.reporting.ReportedFigures;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;
import rw.ragis.taxintel.internal.domain.ReviewNote;
import rw.ragis.taxintel.internal.domain.ReviewNoteRepository;
import rw.ragis.taxintel.internal.domain.TaxReview;
import rw.ragis.taxintel.internal.domain.TaxReviewRepository;

/**
 * Tax intelligence (master prompt section 11; assumption A-20).
 *
 * <p>For each business (TIN) and month it puts side by side, never merged: room-nights derived from
 * stay records, room-nights the facilities reported, the reporting coverage, and the RRA declaration
 * where an interface provides one. Differences beyond configured tolerances raise <em>indicators</em>
 * that suggest a human review. Occupancy is not revenue, and nothing here computes a tax liability:
 * only an outcome confirmed by an RRA supervisor in a review is a verified finding.
 */
@Service
public class TaxIntelligenceService {

    static final ZoneId RWANDA = ZoneId.of("Africa/Kigali");
    private static final Set<RagisRole> RRA_ROLES = EnumSet.of(RagisRole.RRA_ANALYST, RagisRole.RRA_SUPERVISOR);
    private static final Set<String> ANALYSED_STATUSES = Set.of("ACTIVE", "SUSPENDED", "CLOSED");

    public enum Indicator {
        REPORTING_INCOMPLETE("Daily reports are missing for some days of the period; reported figures are incomplete.", false),
        REPORTED_DIFFERS_FROM_RECORDS("Reported room-nights differ from those derived from stay records beyond the tolerance.", true),
        DECLARED_BELOW_REPORTED("Declared room-nights are below reported room-nights beyond the tolerance.", true),
        NO_DECLARATION("No declaration was found for the period in the declaration source.", false),
        DECLARATION_UNAVAILABLE("The declaration source is not available; no comparison with declarations was made.", false);

        public final String explanation;
        public final boolean suggestsReview;

        Indicator(String explanation, boolean suggestsReview) {
            this.explanation = explanation;
            this.suggestsReview = suggestsReview;
        }
    }

    public record BusinessMonth(UUID businessId, String tin, String businessName, List<RegistryFacility> facilities,
                                YearMonth period, boolean partial, long derivedRoomNights, long reportedRoomNights,
                                int reportedDays, int expectedDays, int coveragePct, DeclarationResult declaration,
                                long reportedMinusDerived, Long declaredMinusReported, List<Indicator> indicators,
                                UUID activeReviewId) {

        public boolean reviewSuggested() {
            return indicators.stream().anyMatch(i -> i.suggestsReview);
        }
    }

    public record ReviewDetails(TaxReview review, String tin, String businessName, List<ReviewNote> notes,
                                boolean canPropose, boolean canDecide) {
    }

    private final FacilityDirectory facilities;
    private final StayStatistics stays;
    private final ReportedFigures reports;
    private final TaxDeclarationSource declarations;
    private final TaxReviewRepository reviews;
    private final ReviewNoteRepository notes;
    private final TaxIntelProperties properties;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final SecureRandom random = new SecureRandom();

    TaxIntelligenceService(FacilityDirectory facilities, StayStatistics stays, ReportedFigures reports,
                           TaxDeclarationSource declarations, TaxReviewRepository reviews, ReviewNoteRepository notes,
                           TaxIntelProperties properties, CurrentUser currentUser, AuditRecorder audit) {
        this.facilities = facilities;
        this.stays = stays;
        this.reports = reports;
        this.declarations = declarations;
        this.reviews = reviews;
        this.notes = notes;
        this.properties = properties;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    // ---- Analysis -----------------------------------------------------------------------------------

    @Transactional
    public List<BusinessMonth> overview(YearMonth month) {
        RagisPrincipal actor = rra("TAX_OVERVIEW_VIEW");
        List<BusinessMonth> rows = analyse(actor, month, null);
        audit.record(AuditEntry.success("TAX_OVERVIEW_VIEWED", "TAX_INTELLIGENCE", null, null,
                Map.of("period", month.toString(), "businesses", rows.size())));
        return rows;
    }

    @Transactional
    public List<BusinessMonth> trend(UUID businessId, int months) {
        RagisPrincipal actor = rra("TAX_TREND_VIEW");
        if (months < 1 || months > 12) {
            throw new FieldValidationException("months", "Choose between 1 and 12 months.");
        }
        YearMonth current = YearMonth.now(RWANDA);
        List<BusinessMonth> result = new ArrayList<>();
        for (int i = months - 1; i >= 0; i--) {
            result.addAll(analyse(actor, current.minusMonths(i), businessId));
        }
        if (result.isEmpty()) {
            throw new NotFoundException("business");
        }
        audit.record(AuditEntry.success("TAX_TREND_VIEWED", "BUSINESS", businessId, null, Map.of("months", months)));
        return result;
    }

    private List<BusinessMonth> analyse(RagisPrincipal actor, YearMonth month, UUID onlyBusiness) {
        LocalDate yesterday = LocalDate.now(RWANDA).minusDays(1);
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth().isAfter(yesterday) ? yesterday : month.atEndOfMonth();
        if (to.isBefore(from)) {
            throw new FieldValidationException("month", "Choose a month that has started (data is complete up to yesterday).");
        }
        boolean partial = to.isBefore(month.atEndOfMonth());
        Map<UUID, List<RegistryFacility>> byBusiness = facilities.visibleTo(actor).stream()
                .filter(f -> ANALYSED_STATUSES.contains(f.status()))
                .filter(f -> onlyBusiness == null || onlyBusiness.equals(f.businessId()))
                .collect(Collectors.groupingBy(RegistryFacility::businessId, LinkedHashMap::new, Collectors.toList()));
        List<UUID> facilityIds = byBusiness.values().stream().flatMap(List::stream).map(RegistryFacility::id).toList();
        Map<UUID, Long> derived = stays.roomNights(facilityIds, from, to);
        Map<UUID, List<ReportedFigures.FacilityDay>> reported = reports.submitted(facilityIds, from, to).stream()
                .collect(Collectors.groupingBy(ReportedFigures.FacilityDay::facilityId));
        Map<UUID, UUID> activeReviews = new HashMap<>();
        reviews.findByPeriodAndStatusNot(month.toString(), TaxReview.Status.CLOSED)
                .forEach(r -> activeReviews.put(r.getBusinessId(), r.getId()));

        List<BusinessMonth> rows = new ArrayList<>();
        for (Map.Entry<UUID, List<RegistryFacility>> e : byBusiness.entrySet()) {
            List<RegistryFacility> list = e.getValue();
            long derivedSum = list.stream().mapToLong(f -> derived.getOrDefault(f.id(), 0L)).sum();
            long reportedSum = 0;
            int reportedDays = 0;
            int expectedDays = 0;
            for (RegistryFacility f : list) {
                List<ReportedFigures.FacilityDay> days = reported.getOrDefault(f.id(), List.of());
                reportedSum += days.stream().mapToLong(ReportedFigures.FacilityDay::roomNights).sum();
                reportedDays += days.size();
                expectedDays += expectedDays(f, from, to);
            }
            int coverage = expectedDays == 0 ? 100 : (int) Math.min(100, Math.round(100.0 * reportedDays / expectedDays));
            RegistryFacility first = list.getFirst();
            DeclarationResult declaration = first.businessTin() == null
                    ? new DeclarationResult(TaxDeclarationSource.Status.NOT_FOUND, null, "NO_TIN")
                    : declarations.accommodationDeclaration(first.businessTin(), month);
            Long declared = declaration.status() == TaxDeclarationSource.Status.FOUND && declaration.declaration() != null
                    ? declaration.declaration().declaredRoomNights() : null;
            List<Indicator> indicators = indicators(coverage, derivedSum, reportedSum, declaration, declared);
            rows.add(new BusinessMonth(e.getKey(), first.businessTin(), first.businessName(), list, month, partial,
                    derivedSum, reportedSum, reportedDays, expectedDays, coverage, declaration, reportedSum - derivedSum,
                    declared == null ? null : declared - reportedSum, indicators, activeReviews.get(e.getKey())));
        }
        return rows;
    }

    List<Indicator> indicators(int coverage, long derived, long reported, DeclarationResult declaration, Long declared) {
        List<Indicator> found = new ArrayList<>();
        double tolerance = properties.differenceTolerancePct() / 100.0;
        if (coverage < 100) {
            found.add(Indicator.REPORTING_INCOMPLETE);
        }
        if (Math.abs(reported - derived) > Math.max(1, Math.round(derived * tolerance))) {
            found.add(Indicator.REPORTED_DIFFERS_FROM_RECORDS);
        }
        switch (declaration.status()) {
            case UNAVAILABLE -> found.add(Indicator.DECLARATION_UNAVAILABLE);
            case NOT_FOUND -> found.add(Indicator.NO_DECLARATION);
            case FOUND -> {
                if (declared != null && reported >= properties.minimumRoomNights()
                        && declared < Math.round(reported * (1 - tolerance))) {
                    found.add(Indicator.DECLARED_BELOW_REPORTED);
                }
            }
        }
        return found;
    }

    private static int expectedDays(RegistryFacility f, LocalDate from, LocalDate to) {
        if (!"ACTIVE".equals(f.status())) {
            return 0;
        }
        LocalDate start = f.activeSince() == null ? from : LocalDate.ofInstant(f.activeSince(), RWANDA);
        if (start.isBefore(from)) {
            start = from;
        }
        return start.isAfter(to) ? 0 : (int) ChronoUnit.DAYS.between(start, to) + 1;
    }

    // ---- Human review -------------------------------------------------------------------------------

    @Transactional
    public TaxReview openReview(UUID businessId, YearMonth month) {
        RagisPrincipal actor = rra("TAX_REVIEW_OPEN");
        BusinessMonth m = analyse(actor, month, businessId).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("business"));
        if (m.activeReviewId() != null) {
            throw new ConflictException("tax-review.exists", "A review for this business and month is already open.");
        }
        UUID id = rw.ragis.shared.Ids.newId();
        TaxReview review = new TaxReview(id, newReference(), businessId, month.toString(),
                m.indicators().stream().map(Enum::name).collect(Collectors.joining(",")), m.derivedRoomNights(),
                m.reportedRoomNights(), m.coveragePct(), m.declaredMinusReported() == null ? null
                : m.declaredMinusReported() + m.reportedRoomNights(), m.declaration().source(), actor.subject());
        try {
            reviews.saveAndFlush(review);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("tax-review.exists", "A review for this business and month is already open.");
        }
        audit.record(AuditEntry.success("TAX_REVIEW_OPENED", "TAX_REVIEW", id, null, Map.of("period", month.toString())));
        return review;
    }

    @Transactional(readOnly = true)
    public List<TaxReview> openReviews() {
        rra("TAX_REVIEWS_VIEW");
        return reviews.findByStatusInOrderByOpenedAtDesc(List.of(TaxReview.Status.OPEN, TaxReview.Status.PROPOSED));
    }

    @Transactional(readOnly = true)
    public List<TaxReview> closedReviews() {
        rra("TAX_REVIEWS_VIEW");
        return reviews.findByStatusInOrderByOpenedAtDesc(List.of(TaxReview.Status.CLOSED));
    }

    @Transactional
    public ReviewDetails review(UUID id) {
        RagisPrincipal actor = rra("TAX_REVIEW_VIEW");
        TaxReview r = reviews.findById(id).orElseThrow(() -> new NotFoundException("tax review"));
        RegistryFacility any = facilities.visibleTo(actor).stream().filter(f -> r.getBusinessId().equals(f.businessId()))
                .findFirst().orElse(null);
        audit.record(AuditEntry.success("TAX_REVIEW_VIEWED", "TAX_REVIEW", id, null, Map.of()));
        boolean supervisor = actor.hasRole(RagisRole.RRA_SUPERVISOR);
        return new ReviewDetails(r, any == null ? null : any.businessTin(), any == null ? null : any.businessName(),
                notes.findByReviewIdOrderByCreatedAtAsc(id), r.getStatus() == TaxReview.Status.OPEN,
                supervisor && r.getStatus() == TaxReview.Status.PROPOSED && !actor.subject().equals(r.getProposedBy()));
    }

    @Transactional
    public void addNote(UUID id, String body) {
        RagisPrincipal actor = rra("TAX_REVIEW_NOTE");
        TaxReview r = reviews.findById(id).orElseThrow(() -> new NotFoundException("tax review"));
        if (r.getStatus() == TaxReview.Status.CLOSED) {
            throw new BusinessRuleException("tax-review.closed", "This review is closed.");
        }
        notes.save(new ReviewNote(id, "NOTE", clean(body, "body"), actor.subject(), actor.username()));
        audit.record(AuditEntry.success("TAX_REVIEW_NOTE_ADDED", "TAX_REVIEW", id, null, Map.of()));
    }

    @Transactional
    public void propose(UUID id, long expectedVersion, TaxReview.Outcome outcome, String justification) {
        RagisPrincipal actor = rra("TAX_REVIEW_PROPOSE");
        TaxReview r = load(id, expectedVersion);
        if (r.getStatus() != TaxReview.Status.OPEN) {
            throw new BusinessRuleException("tax-review.not-open", "An outcome was already proposed for this review.");
        }
        r.propose(outcome, actor.subject());
        notes.save(new ReviewNote(id, "PROPOSAL", outcome.name() + ": " + clean(justification, "justification"),
                actor.subject(), actor.username()));
        audit.record(AuditEntry.success("TAX_REVIEW_OUTCOME_PROPOSED", "TAX_REVIEW", id, null, Map.of("outcome", outcome.name())));
    }

    /** The verified finding: an RRA supervisor other than the proposer confirms (or changes) the outcome. */
    @Transactional
    public void decide(UUID id, long expectedVersion, TaxReview.Outcome outcome, String note) {
        RagisPrincipal actor = rra("TAX_REVIEW_DECIDE");
        if (!actor.hasRole(RagisRole.RRA_SUPERVISOR)) {
            audit.recordIndependently(AuditEntry.denied("TAX_REVIEW_DECIDE", "TAX_REVIEW", id, null));
            throw new ForbiddenException("tax-review.supervisor-only", "Only an RRA supervisor can confirm an outcome.");
        }
        TaxReview r = load(id, expectedVersion);
        if (r.getStatus() != TaxReview.Status.PROPOSED) {
            throw new BusinessRuleException("tax-review.not-proposed", "No outcome has been proposed for this review yet.");
        }
        if (actor.subject().equals(r.getProposedBy())) {
            throw new ForbiddenException("tax-review.same-person", "The outcome must be confirmed by someone other than its proposer.");
        }
        r.close(outcome, actor.subject());
        notes.save(new ReviewNote(id, "DECISION", outcome.name() + ": " + clean(note, "note"), actor.subject(), actor.username()));
        audit.record(AuditEntry.success("TAX_REVIEW_CLOSED", "TAX_REVIEW", id, null, Map.of("outcome", outcome.name())));
    }

    // ---- Helpers ------------------------------------------------------------------------------------

    private TaxReview load(UUID id, long expectedVersion) {
        TaxReview r = reviews.findById(id).orElseThrow(() -> new NotFoundException("tax review"));
        if (r.getVersion() == null || r.getVersion() != expectedVersion) {
            throw new ConflictException("tax-review.stale", "This review was changed meanwhile. Reload and try again.");
        }
        return r;
    }

    private static String clean(String text, String field) {
        String t = text == null ? "" : text.strip();
        if (t.length() < 3) {
            throw new FieldValidationException(field, "Write a few words.");
        }
        return t;
    }

    private RagisPrincipal rra(String action) {
        RagisPrincipal actor = currentUser.get();
        if (!actor.hasAnyRole(RRA_ROLES)) {
            audit.recordIndependently(AuditEntry.denied(action, "TAX_INTELLIGENCE", null, null));
            throw new ForbiddenException("tax.forbidden", "Tax intelligence is available to RRA officers only.");
        }
        return actor;
    }

    private String newReference() {
        final String alphabet = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("TR-").append(YearMonth.now(RWANDA).getYear()).append('-');
            for (int i = 0; i < 6; i++) {
                sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            if (!reviews.existsByReference(sb.toString())) {
                return sb.toString();
            }
        }
        throw new IllegalStateException("Could not allocate a review reference");
    }
}
