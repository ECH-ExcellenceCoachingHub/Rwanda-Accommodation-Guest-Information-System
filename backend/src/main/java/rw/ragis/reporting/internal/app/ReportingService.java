package rw.ragis.reporting.internal.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.accommodation.FacilityDirectory;
import rw.ragis.accommodation.FacilityDirectory.RegistryFacility;
import rw.ragis.accommodation.FacilityWorkplaces;
import rw.ragis.accommodation.FacilityWorkplaces.Workplace;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.guest.GuestDirectory;
import rw.ragis.hotelops.StayStatistics;
import rw.ragis.hotelops.StayStatistics.DailyFigures;
import rw.ragis.reporting.ReportedFigures;
import rw.ragis.reporting.internal.domain.DailyReport;
import rw.ragis.reporting.internal.domain.DailyReportRepository;
import rw.ragis.reporting.internal.domain.DailyReportRevision;
import rw.ragis.reporting.internal.domain.DailyReportRevisionRepository;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;

/**
 * Daily reporting (master prompt section 9; assumption A-18).
 *
 * <ul>
 *   <li>Figures are computed from the stay and guest records for a completed Rwanda calendar day.</li>
 *   <li>Facility staff review and submit them once per day; the figures submitted must be the ones
 *       reviewed (if records changed meanwhile, the submission is refused and must be reviewed again).</li>
 *   <li>A report is due by {@code dueHour} the next day; later first submissions are marked late.</li>
 *   <li>If records change afterwards, the facility manager submits an amendment with a reason; all
 *       revisions are kept.</li>
 *   <li>RNP sees submission status and figures for facilities within its jurisdiction.</li>
 * </ul>
 */
@Service
public class ReportingService implements ReportedFigures {

    static final ZoneId RWANDA = ZoneId.of("Africa/Kigali");
    static final int MAX_RANGE_DAYS = 92;
    private static final Set<RagisRole> RNP_ROLES = EnumSet.of(RagisRole.RNP_OFFICER, RagisRole.RNP_SUPERVISOR);

    public record Preview(LocalDate date, Figures current, Optional<Submitted> report, boolean differs, Instant dueAt,
                          String blockedReason) {
    }

    public record Submitted(DailyReport report, List<DailyReportRevision> revisions) {
        public Figures figures() {
            return Figures.of(revisions.getLast().figures());
        }
    }

    public record DayStatus(LocalDate date, String status) {
    }

    public record FacilityCompliance(RegistryFacility facility, int expected, int onTime, int late, int missing,
                                     int amended, List<DayStatus> days) {
    }

    private final DailyReportRepository reports;
    private final DailyReportRevisionRepository revisions;
    private final StayStatistics stays;
    private final GuestDirectory guests;
    private final FacilityWorkplaces workplaces;
    private final FacilityDirectory directory;
    private final ReportingProperties properties;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;

    ReportingService(DailyReportRepository reports, DailyReportRevisionRepository revisions, StayStatistics stays,
                     GuestDirectory guests, FacilityWorkplaces workplaces, FacilityDirectory directory,
                     ReportingProperties properties, CurrentUser currentUser, AuditRecorder audit) {
        this.reports = reports;
        this.revisions = revisions;
        this.stays = stays;
        this.guests = guests;
        this.workplaces = workplaces;
        this.directory = directory;
        this.properties = properties;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    public static LocalDate today() {
        return LocalDate.now(RWANDA);
    }

    // ---- Facility side ------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Preview preview(UUID facilityId, LocalDate date) {
        staff(facilityId, "DAILY_REPORT_VIEW");
        return previewOf(facilityId, date);
    }

    @Transactional
    public Submitted submit(UUID facilityId, LocalDate date, Figures reviewed, String note) {
        RagisPrincipal actor = staff(facilityId, "DAILY_REPORT_SUBMIT");
        Preview p = previewOf(facilityId, date);
        if (p.report().isPresent()) {
            throw new ConflictException("report.already-submitted",
                    "The report for this day was already submitted. Submit an amendment if the figures changed.");
        }
        if (p.blockedReason() != null) {
            throw new BusinessRuleException("report.not-allowed", p.blockedReason());
        }
        requireReviewed(p.current(), reviewed);
        boolean late = Instant.now().isAfter(p.dueAt());
        DailyReport report;
        try {
            report = reports.saveAndFlush(new DailyReport(facilityId, date, late, actor.subject()));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("report.already-submitted", "The report for this day was already submitted.");
        }
        revisions.save(new DailyReportRevision(report.getId(), 1, p.current().toArray(), clean(note), actor.subject()));
        audit.record(AuditEntry.success("DAILY_REPORT_SUBMITTED", "DAILY_REPORT", report.getId(), facilityId,
                Map.of("date", date.toString(), "late", late)));
        return new Submitted(report, revisions.findByReportIdOrderByRevisionAsc(report.getId()));
    }

    @Transactional
    public Submitted amend(UUID facilityId, LocalDate date, int expectedRevision, Figures reviewed, String reason) {
        RagisPrincipal actor = staff(facilityId, "DAILY_REPORT_AMEND");
        if (!workplace(actor, facilityId, "DAILY_REPORT_AMEND").manager()) {
            audit.recordIndependently(AuditEntry.denied("DAILY_REPORT_AMEND", "FACILITY", facilityId, facilityId));
            throw new ForbiddenException("report.manager-only", "Only the facility manager may amend a submitted report.");
        }
        DailyReport report = reports.findByFacilityIdAndReportDate(facilityId, date)
                .orElseThrow(() -> new NotFoundException("daily report"));
        if (report.getCurrentRevision() != expectedRevision) {
            throw new ConflictException("report.stale", "This report was amended meanwhile. Review it again.");
        }
        if (date.isBefore(today().minusDays(properties.amendDays()))) {
            throw new BusinessRuleException("report.amend-window-passed",
                    "Reports can be amended for " + properties.amendDays() + " days. Contact RNP for older corrections.");
        }
        Figures current = previewOf(facilityId, date).current();
        requireReviewed(current, reviewed);
        DailyReportRevision last = revisions.findByReportIdAndRevision(report.getId(), report.getCurrentRevision())
                .orElseThrow();
        if (Arrays.equals(last.figures(), current.toArray())) {
            throw new BusinessRuleException("report.unchanged", "The figures have not changed since the last submission.");
        }
        String why = clean(reason);
        if (why == null || why.length() < 5) {
            throw new FieldValidationException("reason", "Explain why the report is amended.");
        }
        int revision = report.amend();
        reports.saveAndFlush(report);
        revisions.save(new DailyReportRevision(report.getId(), revision, current.toArray(), why, actor.subject()));
        audit.record(AuditEntry.success("DAILY_REPORT_AMENDED", "DAILY_REPORT", report.getId(), facilityId,
                Map.of("date", date.toString(), "revision", revision)));
        return new Submitted(report, revisions.findByReportIdOrderByRevisionAsc(report.getId()));
    }

    /** The facility's reports for a period, plus which days still need one. */
    @Transactional(readOnly = true)
    public List<DayStatus> calendar(UUID facilityId, LocalDate from, LocalDate to) {
        staff(facilityId, "DAILY_REPORTS_VIEW");
        checkRange(from, to);
        Map<LocalDate, DailyReport> byDate = reports.findByFacilityIdAndReportDateBetweenOrderByReportDateDesc(
                facilityId, from, to).stream().collect(Collectors.toMap(DailyReport::getReportDate, Function.identity()));
        List<DayStatus> days = new ArrayList<>();
        for (LocalDate d = to; !d.isBefore(from); d = d.minusDays(1)) {
            days.add(new DayStatus(d, status(byDate.get(d), d)));
        }
        return days;
    }

    // ---- Institutional side (RNP) ------------------------------------------------------------------

    @Transactional
    public List<FacilityCompliance> compliance(LocalDate from, LocalDate to) {
        RagisPrincipal actor = institutional("REPORTING_COMPLIANCE_VIEW");
        checkRange(from, to);
        LocalDate lastDue = today().minusDays(1);
        List<RegistryFacility> active = directory.visibleTo(actor).stream()
                .filter(f -> "ACTIVE".equals(f.status())).toList();
        Map<UUID, Map<LocalDate, DailyReport>> byFacility = new HashMap<>();
        if (!active.isEmpty()) {
            reports.findByFacilityIdInAndReportDateBetween(active.stream().map(RegistryFacility::id).toList(), from, to)
                    .forEach(r -> byFacility.computeIfAbsent(r.getFacilityId(), k -> new HashMap<>()).put(r.getReportDate(), r));
        }
        List<FacilityCompliance> result = new ArrayList<>();
        for (RegistryFacility f : active) {
            LocalDate start = f.activeSince() == null ? from
                    : max(from, LocalDate.ofInstant(f.activeSince(), RWANDA));
            Map<LocalDate, DailyReport> own = byFacility.getOrDefault(f.id(), Map.of());
            int expected = 0, onTime = 0, late = 0, missing = 0, amended = 0;
            List<DayStatus> days = new ArrayList<>();
            for (LocalDate d = to; !d.isBefore(from); d = d.minusDays(1)) {
                DailyReport r = own.get(d);
                boolean required = !d.isBefore(start) && !d.isAfter(lastDue);
                String s = r != null ? status(r, d) : required ? status(null, d) : "NOT_REQUIRED";
                days.add(new DayStatus(d, s));
                if (required) {
                    expected++;
                    if (r == null) {
                        if ("MISSING".equals(s)) {
                            missing++;
                        }
                    } else {
                        if (r.isSubmittedLate()) {
                            late++;
                        } else {
                            onTime++;
                        }
                        if (r.getStatus() == DailyReport.Status.AMENDED) {
                            amended++;
                        }
                    }
                }
            }
            result.add(new FacilityCompliance(f, expected, onTime, late, missing, amended, days));
        }
        audit.record(AuditEntry.success("REPORTING_COMPLIANCE_VIEWED", "DAILY_REPORT", null, null, Map.of(
                "from", from.toString(), "to", to.toString(), "facilities", result.size())));
        return result;
    }

    @Transactional
    public List<Submitted> facilityReports(UUID facilityId, LocalDate from, LocalDate to) {
        RagisPrincipal actor = institutional("FACILITY_REPORTS_VIEW");
        checkRange(from, to);
        directory.visible(actor, facilityId).orElseThrow(() -> {
            audit.recordIndependently(AuditEntry.denied("FACILITY_REPORTS_VIEW", "FACILITY", facilityId, null));
            return new NotFoundException("facility");
        });
        List<DailyReport> found = reports.findByFacilityIdAndReportDateBetweenOrderByReportDateDesc(facilityId, from, to);
        Map<UUID, List<DailyReportRevision>> revs = revisions.findByReportIdIn(found.stream().map(DailyReport::getId).toList())
                .stream().collect(Collectors.groupingBy(DailyReportRevision::getReportId));
        audit.record(AuditEntry.success("FACILITY_REPORTS_VIEWED", "DAILY_REPORT", null, facilityId, Map.of(
                "from", from.toString(), "to", to.toString())));
        return found.stream().map(r -> new Submitted(r, revs.getOrDefault(r.getId(), List.of()).stream()
                .sorted((a, b) -> Integer.compare(a.getRevision(), b.getRevision())).toList())).toList();
    }

    // ---- Public API for analysis modules ----------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<FacilityDay> submitted(java.util.Collection<UUID> facilityIds, LocalDate from, LocalDate to) {
        if (facilityIds.isEmpty()) {
            return List.of();
        }
        List<DailyReport> found = reports.findByFacilityIdInAndReportDateBetween(facilityIds, from, to);
        Map<UUID, DailyReportRevision> current = revisions.findByReportIdIn(found.stream().map(DailyReport::getId).toList())
                .stream().collect(Collectors.toMap(DailyReportRevision::getReportId, Function.identity(),
                        (a, b) -> a.getRevision() >= b.getRevision() ? a : b));
        return found.stream().map(r -> {
            Figures f = Figures.of(current.get(r.getId()).figures());
            return new FacilityDay(r.getFacilityId(), r.getReportDate(), r.getCurrentRevision(), r.isSubmittedLate(),
                    f.checkIns(), f.activeStays(), f.occupiedRooms(), f.availableRooms(), f.roomNights());
        }).toList();
    }

    // ---- Helpers ------------------------------------------------------------------------------------

    private Preview previewOf(UUID facilityId, LocalDate date) {
        Figures current = compute(facilityId, date);
        Optional<Submitted> existing = reports.findByFacilityIdAndReportDate(facilityId, date)
                .map(r -> new Submitted(r, revisions.findByReportIdOrderByRevisionAsc(r.getId())));
        boolean differs = existing.map(s -> !Arrays.equals(s.revisions().getLast().figures(), current.toArray()))
                .orElse(false);
        String blocked = null;
        if (!date.isBefore(today())) {
            blocked = "A day can be reported once it is over.";
        } else if (existing.isEmpty() && date.isBefore(today().minusDays(properties.backfillDays()))) {
            blocked = "Reports older than " + properties.backfillDays() + " days cannot be submitted here. Contact RNP.";
        }
        return new Preview(date, current, existing, differs, dueAt(date), blocked);
    }

    private Figures compute(UUID facilityId, LocalDate date) {
        DailyFigures d = stays.daily(facilityId, date);
        Instant start = date.atStartOfDay(RWANDA).toInstant();
        Instant end = date.plusDays(1).atStartOfDay(RWANDA).toInstant();
        long registrations = guests.newRegistrations(facilityId, start, end);
        long unverified = guests.unverifiedAmong(d.inHouseGuestIds());
        return new Figures((int) registrations, (int) d.checkIns(), (int) d.checkOuts(), (int) d.activeStays(),
                (int) d.occupiedRooms(), (int) Math.max(0, d.roomsInService() - d.occupiedRooms()), (int) d.roomNights(),
                (int) d.cancelledStays(), (int) d.corrections(), (int) unverified);
    }

    Instant dueAt(LocalDate date) {
        return date.plusDays(1).atTime(properties.dueHour(), 0).atZone(RWANDA).toInstant();
    }

    private String status(DailyReport r, LocalDate d) {
        if (r != null) {
            return r.getStatus() == DailyReport.Status.AMENDED ? "AMENDED" : r.isSubmittedLate() ? "LATE" : "SUBMITTED";
        }
        if (!d.isBefore(today())) {
            return "OPEN";
        }
        return Instant.now().isAfter(dueAt(d)) ? "MISSING" : "DUE";
    }

    private static void requireReviewed(Figures current, Figures reviewed) {
        if (reviewed == null || !Arrays.equals(current.toArray(), reviewed.toArray())) {
            throw new ConflictException("report.figures-changed",
                    "The figures changed since you reviewed them (new records were entered). Review them again.");
        }
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new FieldValidationException("from", "Choose a valid period.");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_RANGE_DAYS) {
            throw new FieldValidationException("to", "Choose a period of at most " + MAX_RANGE_DAYS + " days.");
        }
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private RagisPrincipal staff(UUID facilityId, String action) {
        RagisPrincipal actor = currentUser.get();
        workplace(actor, facilityId, action);
        return actor;
    }

    private Workplace workplace(RagisPrincipal actor, UUID facilityId, String action) {
        return workplaces.workplace(actor, facilityId).orElseThrow(() -> {
            audit.recordIndependently(AuditEntry.denied(action, "FACILITY", facilityId, null));
            return new NotFoundException("facility");
        });
    }

    private RagisPrincipal institutional(String action) {
        RagisPrincipal actor = currentUser.get();
        if (!actor.hasAnyRole(RNP_ROLES)) {
            audit.recordIndependently(AuditEntry.denied(action, "DAILY_REPORT", null, null));
            throw new ForbiddenException("report.forbidden", "You are not permitted to view facility reports.");
        }
        return actor;
    }
}
