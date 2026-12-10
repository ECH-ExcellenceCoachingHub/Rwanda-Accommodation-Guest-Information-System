package rw.ragis.exchange.internal.app;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.FacilityDirectory;
import rw.ragis.accommodation.FacilityDirectory.RegistryFacility;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.exchange.internal.domain.AccessLogEntry;
import rw.ragis.exchange.internal.domain.AccessLogRepository;
import rw.ragis.exchange.internal.domain.InformationRequest;
import rw.ragis.exchange.internal.domain.InformationRequestRepository;
import rw.ragis.exchange.internal.domain.RequestCategory;
import rw.ragis.exchange.internal.domain.RequestDecision;
import rw.ragis.exchange.internal.domain.RequestDecisionRepository;
import rw.ragis.guest.GuestDirectory;
import rw.ragis.guest.GuestDirectory.GuestRef;
import rw.ragis.hotelops.StayRecords;
import rw.ragis.hotelops.StayRecords.StayRecord;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.Institution;
import rw.ragis.security.Jurisdiction;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;
import rw.ragis.shared.crypto.PersonalDataProtector;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;

/**
 * Institutional information exchange (master prompt section 10; assumption A-19).
 *
 * <ul>
 *   <li>Requests state purpose, legal basis, subject and period; the requester's role must be
 *       allowed for the category.</li>
 *   <li>A reviewer with the category's reviewer role decides; never the requester. The reviewer must
 *       have jurisdiction over the subject (facility) or over the requester (guest history).</li>
 *   <li>Approved data is delivered only to the requester, only until the request expires, limited
 *       to the facilities the approval covered and the requester may see. Every delivery is logged.</li>
 *   <li>Security auditors see all requests, decisions and access logs, but never the data.</li>
 * </ul>
 */
@Service
public class InformationRequestService {

    static final ZoneId RWANDA = ZoneId.of("Africa/Kigali");
    private static final String SCOPE_ALL = "ALL";

    public record NewRequest(RequestCategory category, String purpose, String legalBasis, LocalDate periodFrom,
                             LocalDate periodTo, IdentityDocumentType documentType, String issuingCountry,
                             String documentNumber, UUID facilityId) {

        @Override
        public String toString() {
            return "NewRequest[" + category + "]";
        }
    }

    public record Details(InformationRequest request, String effectiveStatus, RegistryFacility facility,
                          List<RequestDecision> decisions, List<AccessLogEntry> accessLog, boolean canReview,
                          boolean canWithdraw, boolean canAccessData) {
    }

    /** Delivered data: stays with the facility and, for guest history, the guest reference. */
    public record Delivery(InformationRequest request, GuestRef guest, List<DeliveredStay> stays) {
    }

    public record DeliveredStay(StayRecord stay, RegistryFacility facility, String guestNationality) {
    }

    private final InformationRequestRepository requests;
    private final RequestDecisionRepository decisions;
    private final AccessLogRepository accessLog;
    private final ExchangeProperties properties;
    private final FacilityDirectory facilities;
    private final GuestDirectory guests;
    private final StayRecords stays;
    private final PersonalDataProtector protector;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final SecureRandom random = new SecureRandom();

    InformationRequestService(InformationRequestRepository requests, RequestDecisionRepository decisions,
                              AccessLogRepository accessLog, ExchangeProperties properties, FacilityDirectory facilities,
                              GuestDirectory guests, StayRecords stays, PersonalDataProtector protector,
                              CurrentUser currentUser, AuditRecorder audit) {
        this.requests = requests;
        this.decisions = decisions;
        this.accessLog = accessLog;
        this.properties = properties;
        this.facilities = facilities;
        this.guests = guests;
        this.stays = stays;
        this.protector = protector;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    // ---- Requesting ---------------------------------------------------------------------------------

    @Transactional
    public InformationRequest submit(NewRequest in) {
        RagisPrincipal actor = currentUser.get();
        ExchangeProperties.Workflow wf = properties.workflow(in.category());
        if (!actor.hasAnyRole(wf.requesterRoles())) {
            audit.recordIndependently(AuditEntry.denied("INFORMATION_REQUEST_SUBMIT", "INFORMATION_REQUEST", null, null));
            throw new ForbiddenException("exchange.not-requester", "Your role may not submit this kind of request.");
        }
        if (in.periodFrom() == null || in.periodTo() == null || in.periodTo().isBefore(in.periodFrom())) {
            throw new FieldValidationException("periodTo", "The period must end on or after its start.");
        }
        if (in.periodFrom().isAfter(LocalDate.now(RWANDA))) {
            throw new FieldValidationException("periodFrom", "The period cannot start in the future.");
        }
        if (ChronoUnit.DAYS.between(in.periodFrom(), in.periodTo()) >= wf.maxPeriodDays()) {
            throw new FieldValidationException("periodTo", "This kind of request may cover at most " + wf.maxPeriodDays() + " days.");
        }
        UUID id = rw.ragis.shared.Ids.newId();
        Jurisdiction j = actor.jurisdiction() == null ? Jurisdiction.NONE : actor.jurisdiction();
        InformationRequest r = new InformationRequest(id, newReference(), in.category(), actor.subject(), actor.username(),
                actor.institution().name(), j.province(), j.district(), in.purpose().strip(), in.legalBasis().strip(),
                in.periodFrom(), in.periodTo(), Instant.now().plus(wf.reviewDays(), ChronoUnit.DAYS));
        switch (in.category()) {
            case GUEST_STAY_HISTORY -> {
                if (in.documentType() == null || in.issuingCountry() == null || in.documentNumber() == null) {
                    throw new FieldValidationException("documentNumber", "Identify the person by their identity document.");
                }
                String number = guests.normalizeDocumentNumber(in.documentNumber());
                String problem = guests.documentFormatProblem(in.documentType(), in.issuingCountry(), number);
                if (problem != null) {
                    throw new FieldValidationException("documentNumber", problem);
                }
                r.subjectDocument(in.documentType().name(), in.issuingCountry(),
                        protector.encrypt(number, documentContext(id)), number.substring(Math.max(0, number.length() - 4)),
                        protector.blindIndex("exchange-subject", in.documentType() + "|" + in.issuingCountry() + "|" + number));
            }
            case FACILITY_STAY_RECORDS -> {
                if (in.facilityId() == null || facilities.visible(actor, in.facilityId()).isEmpty()) {
                    throw new FieldValidationException("facilityId", "Choose a facility you can see in the registry.");
                }
                r.subjectFacility(in.facilityId());
            }
        }
        requests.save(r);
        audit.record(AuditEntry.success("INFORMATION_REQUEST_SUBMITTED", "INFORMATION_REQUEST", id, in.facilityId(),
                Map.of("category", in.category().name(), "periodDays",
                        ChronoUnit.DAYS.between(in.periodFrom(), in.periodTo()) + 1)));
        return r;
    }

    @Transactional
    public InformationRequest withdraw(UUID id, long expectedVersion) {
        RagisPrincipal actor = currentUser.get();
        InformationRequest r = load(id);
        if (!r.getRequesterSubject().equals(actor.subject())) {
            throw new NotFoundException("information request");
        }
        requireVersion(r, expectedVersion);
        if (r.getStatus() != InformationRequest.Status.SUBMITTED) {
            throw new BusinessRuleException("exchange.not-pending", "Only requests waiting for review can be withdrawn.");
        }
        r.withdraw();
        decisions.save(new RequestDecision(id, "WITHDRAWN", null, actor.subject(), actor.username()));
        audit.record(AuditEntry.success("INFORMATION_REQUEST_WITHDRAWN", "INFORMATION_REQUEST", id, null, Map.of()));
        return r;
    }

    // ---- Reviewing ----------------------------------------------------------------------------------

    @Transactional
    public InformationRequest decide(UUID id, long expectedVersion, boolean approve, String note) {
        RagisPrincipal actor = currentUser.get();
        InformationRequest r = load(id);
        if (!canReview(actor, r)) {
            audit.recordIndependently(AuditEntry.denied("INFORMATION_REQUEST_DECIDE", "INFORMATION_REQUEST", id, null));
            if (r.getRequesterSubject().equals(actor.subject())) {
                throw new ForbiddenException("exchange.own-request", "You cannot decide on your own request.");
            }
            throw new NotFoundException("information request");
        }
        requireVersion(r, expectedVersion);
        String status = r.effectiveStatus(Instant.now());
        if (!"SUBMITTED".equals(status)) {
            throw new BusinessRuleException("exchange.not-pending", "This request is no longer waiting for review.");
        }
        String clean = note == null || note.isBlank() ? null : note.strip();
        if (!approve && (clean == null || clean.length() < 5)) {
            throw new FieldValidationException("note", "Explain why the request is rejected.");
        }
        if (approve) {
            ExchangeProperties.Workflow wf = properties.workflow(r.getCategory());
            r.approve(actor.subject(), Instant.now().plus(wf.validityDays(), ChronoUnit.DAYS), scopeOf(actor));
        } else {
            r.reject(actor.subject());
        }
        decisions.save(new RequestDecision(id, approve ? "APPROVED" : "REJECTED", clean, actor.subject(), actor.username()));
        audit.record(AuditEntry.success(approve ? "INFORMATION_REQUEST_APPROVED" : "INFORMATION_REQUEST_REJECTED",
                "INFORMATION_REQUEST", id, r.getSubjectFacilityId(), Map.of("category", r.getCategory().name())));
        return r;
    }

    // ---- Reading ------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<InformationRequest> mine(Pageable pageable) {
        return requests.findByRequesterSubject(currentUser.get().subject(), pageable);
    }

    @Transactional(readOnly = true)
    public List<InformationRequest> reviewQueue() {
        RagisPrincipal actor = currentUser.get();
        Set<RequestCategory> categories = Arrays.stream(RequestCategory.values())
                .filter(c -> actor.hasAnyRole(properties.workflow(c).reviewerRoles())).collect(Collectors.toSet());
        if (categories.isEmpty()) {
            return List.of();
        }
        Instant now = Instant.now();
        return requests.findByStatusAndCategoryInOrderBySubmittedAtAsc(InformationRequest.Status.SUBMITTED, categories)
                .stream().filter(r -> "SUBMITTED".equals(r.effectiveStatus(now)) && canReview(actor, r)).toList();
    }

    /** Every request (metadata only), for security auditors. */
    @Transactional
    public Page<InformationRequest> all(Pageable pageable) {
        RagisPrincipal actor = currentUser.get();
        if (!actor.hasRole(RagisRole.SECURITY_AUDITOR)) {
            throw new ForbiddenException("exchange.auditor-only", "Only security auditors can list all requests.");
        }
        audit.record(AuditEntry.success("INFORMATION_REQUESTS_AUDITED", "INFORMATION_REQUEST", null, null, Map.of()));
        return requests.findAll(pageable);
    }

    @Transactional
    public Details details(UUID id) {
        RagisPrincipal actor = currentUser.get();
        InformationRequest r = load(id);
        boolean requester = r.getRequesterSubject().equals(actor.subject());
        boolean reviewer = isReviewerFor(actor, r);
        boolean auditor = actor.hasRole(RagisRole.SECURITY_AUDITOR);
        if (!requester && !reviewer && !auditor) {
            audit.recordIndependently(AuditEntry.denied("INFORMATION_REQUEST_VIEW", "INFORMATION_REQUEST", id, null));
            throw new NotFoundException("information request");
        }
        String status = r.effectiveStatus(Instant.now());
        RegistryFacility facility = r.getSubjectFacilityId() == null ? null
                : facilities.visible(actor, r.getSubjectFacilityId()).orElse(null);
        audit.record(AuditEntry.success("INFORMATION_REQUEST_VIEWED", "INFORMATION_REQUEST", id, null, Map.of()));
        return new Details(r, status, facility, decisions.findByRequestIdOrderByDecidedAtAsc(id),
                accessLog.findByRequestIdOrderByAccessedAtDesc(id),
                "SUBMITTED".equals(status) && canReview(actor, r),
                requester && r.getStatus() == InformationRequest.Status.SUBMITTED,
                requester && "APPROVED".equals(status));
    }

    /** The approved data, for the requester only, while the approval is valid. Every call is logged. */
    @Transactional
    public Delivery deliver(UUID id) {
        RagisPrincipal actor = currentUser.get();
        InformationRequest r = load(id);
        if (!r.getRequesterSubject().equals(actor.subject())) {
            audit.recordIndependently(AuditEntry.denied("INFORMATION_DATA_ACCESS", "INFORMATION_REQUEST", id, null));
            throw new NotFoundException("information request");
        }
        if (!"APPROVED".equals(r.effectiveStatus(Instant.now()))) {
            audit.recordIndependently(AuditEntry.denied("INFORMATION_DATA_ACCESS", "INFORMATION_REQUEST", id, null));
            throw new BusinessRuleException("exchange.not-available",
                    "The data is available only while the request is approved and not expired.");
        }
        Instant from = r.getPeriodFrom().atStartOfDay(RWANDA).toInstant();
        Instant to = r.getPeriodTo().plusDays(1).atStartOfDay(RWANDA).toInstant();
        Map<UUID, RegistryFacility> inScope = facilities.visibleTo(actor).stream()
                .filter(f -> covered(r.getApprovedScope(), f))
                .collect(Collectors.toMap(RegistryFacility::id, f -> f));
        Delivery delivery = switch (r.getCategory()) {
            case GUEST_STAY_HISTORY -> {
                String number = protector.decrypt(r.getSubjectDocumentEnc(), documentContext(id));
                GuestRef guest = guests.findByDocument(IdentityDocumentType.valueOf(r.getSubjectDocumentType()),
                        r.getSubjectIssuingCountry(), number).orElse(null);
                List<DeliveredStay> found = guest == null ? List.of()
                        : stays.forGuest(guest.id(), inScope.keySet(), from, to).stream()
                        .map(s -> new DeliveredStay(s, inScope.get(s.facilityId()), guest.nationality())).toList();
                yield new Delivery(r, guest, found);
            }
            case FACILITY_STAY_RECORDS -> {
                RegistryFacility f = inScope.get(r.getSubjectFacilityId());
                List<StayRecord> records = f == null ? List.of() : stays.forFacility(f.id(), from, to);
                Map<UUID, GuestRef> refs = guests.refs(records.stream().map(StayRecord::guestId).distinct().toList());
                yield new Delivery(r, null, records.stream().map(s -> new DeliveredStay(s, f,
                        refs.containsKey(s.guestId()) ? refs.get(s.guestId()).nationality() : null)).toList());
            }
        };
        accessLog.save(new AccessLogEntry(id, actor.subject(), actor.username(), delivery.stays().size()));
        audit.record(AuditEntry.success("INFORMATION_DATA_ACCESSED", "INFORMATION_REQUEST", id, r.getSubjectFacilityId(),
                Map.of("records", delivery.stays().size())));
        return delivery;
    }

    // ---- Rules --------------------------------------------------------------------------------------

    /** Holds a reviewer role for the category and has jurisdiction over the subject. */
    private boolean isReviewerFor(RagisPrincipal actor, InformationRequest r) {
        if (!actor.hasAnyRole(properties.workflow(r.getCategory()).reviewerRoles())) {
            return false;
        }
        return switch (r.getCategory()) {
            case FACILITY_STAY_RECORDS -> facilities.visible(actor, r.getSubjectFacilityId()).isPresent();
            case GUEST_STAY_HISTORY -> coversRequester(actor.jurisdiction(), r);
        };
    }

    private boolean canReview(RagisPrincipal actor, InformationRequest r) {
        return !r.getRequesterSubject().equals(actor.subject()) && isReviewerFor(actor, r);
    }

    static boolean coversRequester(Jurisdiction reviewer, InformationRequest r) {
        if (reviewer == null || reviewer.isEmpty()) {
            return false;
        }
        if (reviewer.isNational()) {
            return true;
        }
        Jurisdiction requester = new Jurisdiction(r.getRequesterProvince(), r.getRequesterDistrict());
        if (requester.isEmpty() || requester.isNational() || requester.province() == null) {
            return false;
        }
        return reviewer.covers(requester.province(), requester.district());
    }

    /** "ALL" when the reviewer sees the whole registry, otherwise the districts the reviewer covers. */
    private String scopeOf(RagisPrincipal reviewer) {
        if ((reviewer.jurisdiction() != null && reviewer.jurisdiction().isNational())
                || !reviewer.isInstitution(Institution.RNP)) {
            return SCOPE_ALL;
        }
        String districts = facilities.visibleTo(reviewer).stream().map(RegistryFacility::districtCode).distinct().sorted()
                .collect(Collectors.joining(","));
        return districts.isEmpty() ? "NONE" : districts;
    }

    private static boolean covered(String scope, RegistryFacility f) {
        if (scope == null) {
            return false;
        }
        return SCOPE_ALL.equals(scope) || Arrays.asList(scope.split(",")).contains(f.districtCode());
    }

    private InformationRequest load(UUID id) {
        return requests.findById(id).orElseThrow(() -> new NotFoundException("information request"));
    }

    private static void requireVersion(InformationRequest r, long expectedVersion) {
        if (r.getVersion() == null || r.getVersion() != expectedVersion) {
            throw new ConflictException("exchange.stale", "This request was changed meanwhile. Reload and try again.");
        }
    }

    private String newReference() {
        final String alphabet = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("IR-").append(Year.now(RWANDA).getValue()).append('-');
            for (int i = 0; i < 6; i++) {
                sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            if (!requests.existsByReference(sb.toString())) {
                return sb.toString();
            }
        }
        throw new IllegalStateException("Could not allocate a request reference");
    }

    private static String documentContext(UUID id) {
        return "institutional.information_requests:" + id + ":subject_document";
    }
}
