package rw.ragis.reporting.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.accommodation.FacilityDirectory.RegistryFacility;
import rw.ragis.reporting.internal.app.Figures;
import rw.ragis.reporting.internal.app.ReportingService;
import rw.ragis.reporting.internal.app.ReportingService.FacilityCompliance;
import rw.ragis.reporting.internal.app.ReportingService.Preview;
import rw.ragis.reporting.internal.app.ReportingService.Submitted;
import rw.ragis.reporting.internal.domain.DailyReport;

/** Daily reporting API: facility staff submit; RNP views status and figures within its jurisdiction. */
class ReportingController {

    private ReportingController() {
    }

    // ---- Contracts --------------------------------------------------------------------------------

    record FiguresDto(@NotNull @PositiveOrZero Integer newRegistrations, @NotNull @PositiveOrZero Integer checkIns,
                      @NotNull @PositiveOrZero Integer checkOuts, @NotNull @PositiveOrZero Integer activeStays,
                      @NotNull @PositiveOrZero Integer occupiedRooms, @NotNull @PositiveOrZero Integer availableRooms,
                      @NotNull @PositiveOrZero Integer roomNights, @NotNull @PositiveOrZero Integer cancelledStays,
                      @NotNull @PositiveOrZero Integer corrections,
                      @NotNull @PositiveOrZero Integer outstandingVerifications) {

        static FiguresDto of(Figures f) {
            return new FiguresDto(f.newRegistrations(), f.checkIns(), f.checkOuts(), f.activeStays(), f.occupiedRooms(),
                    f.availableRooms(), f.roomNights(), f.cancelledStays(), f.corrections(), f.outstandingVerifications());
        }

        Figures toFigures() {
            return new Figures(newRegistrations, checkIns, checkOuts, activeStays, occupiedRooms, availableRooms,
                    roomNights, cancelledStays, corrections, outstandingVerifications);
        }
    }

    record SubmitReportRequest(@NotNull @Valid FiguresDto reviewed, @Size(max = 500) String note) {
    }

    record AmendReportRequest(@NotNull @Min(1) @Max(1000) Integer expectedRevision, @NotNull @Valid FiguresDto reviewed,
                        @NotNull @Size(min = 5, max = 500) String reason) {
    }

    record RevisionView(int revision, FiguresDto figures, String note, Instant submittedAt) {
    }

    record ReportView(UUID id, LocalDate date, DailyReport.Status status, int currentRevision, boolean late,
                      Instant firstSubmittedAt, Instant lastSubmittedAt, FiguresDto figures, List<RevisionView> revisions) {
    }

    record PreviewView(LocalDate date, FiguresDto current, ReportView report, boolean differs, Instant dueAt,
                       String blockedReason) {
    }

    record DayView(LocalDate date, String status) {
    }

    record FacilityRef(UUID id, String facilityCode, String name, String districtName, String provinceName) {
    }

    record ComplianceView(FacilityRef facility, int expected, int onTime, int late, int missing, int amended,
                          List<DayView> days) {
    }

    static ReportView report(Submitted s) {
        DailyReport r = s.report();
        return new ReportView(r.getId(), r.getReportDate(), r.getStatus(), r.getCurrentRevision(), r.isSubmittedLate(),
                r.getFirstSubmittedAt(), r.getLastSubmittedAt(), FiguresDto.of(s.figures()),
                s.revisions().stream().map(v -> new RevisionView(v.getRevision(), FiguresDto.of(Figures.of(v.figures())),
                        v.getNote(), v.getSubmittedAt())).toList());
    }

    // ---- Facility staff ---------------------------------------------------------------------------

    @RestController
    @Tag(name = "Daily reporting (facility)")
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'HOTEL_RECEPTIONIST')")
    static class Facility {

        private final ReportingService service;

        Facility(ReportingService service) {
            this.service = service;
        }

        @GetMapping("/api/v1/facilities/{facilityId}/daily-reports")
        @Operation(summary = "Report status per day for a period (at most 92 days)")
        List<DayView> calendar(@PathVariable UUID facilityId,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
            return service.calendar(facilityId, from, to).stream().map(d -> new DayView(d.date(), d.status())).toList();
        }

        @GetMapping("/api/v1/facilities/{facilityId}/daily-reports/{date}")
        @Operation(summary = "Figures computed now from the records, and the submitted report if any")
        PreviewView preview(@PathVariable UUID facilityId,
                            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
            Preview p = service.preview(facilityId, date);
            return new PreviewView(p.date(), FiguresDto.of(p.current()), p.report().map(ReportingController::report).orElse(null),
                    p.differs(), p.dueAt(), p.blockedReason());
        }

        @PostMapping("/api/v1/facilities/{facilityId}/daily-reports/{date}")
        @ResponseStatus(HttpStatus.CREATED)
        @Operation(summary = "Submit the reviewed figures for a completed day (once per day)")
        ReportView submit(@PathVariable UUID facilityId,
                          @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                          @Valid @RequestBody SubmitReportRequest request) {
            return report(service.submit(facilityId, date, request.reviewed().toFigures(), request.note()));
        }

        @PostMapping("/api/v1/facilities/{facilityId}/daily-reports/{date}/amendments")
        @ResponseStatus(HttpStatus.CREATED)
        @Operation(summary = "Amend a submitted report with current figures and a reason (facility manager)")
        ReportView amend(@PathVariable UUID facilityId,
                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @Valid @RequestBody AmendReportRequest request) {
            return report(service.amend(facilityId, date, request.expectedRevision(), request.reviewed().toFigures(),
                    request.reason()));
        }
    }

    // ---- RNP --------------------------------------------------------------------------------------

    @RestController
    @Tag(name = "Daily reporting (RNP)")
    @PreAuthorize("hasAnyRole('RNP_OFFICER', 'RNP_SUPERVISOR')")
    static class Institutional {

        private final ReportingService service;

        Institutional(ReportingService service) {
            this.service = service;
        }

        @GetMapping("/api/v1/reporting/compliance")
        @Operation(summary = "Reporting compliance of active facilities in the caller's jurisdiction")
        List<ComplianceView> compliance(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
            return service.compliance(from, to).stream().map(ReportingController.Institutional::compliance).toList();
        }

        @GetMapping("/api/v1/reporting/facilities/{facilityId}/reports")
        @Operation(summary = "Submitted reports of a facility in the caller's jurisdiction, with all revisions")
        List<ReportView> reports(@PathVariable UUID facilityId,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
            return service.facilityReports(facilityId, from, to).stream().map(ReportingController::report).toList();
        }

        private static ComplianceView compliance(FacilityCompliance c) {
            RegistryFacility f = c.facility();
            return new ComplianceView(new FacilityRef(f.id(), f.facilityCode(), f.name(), f.districtName(), f.provinceName()),
                    c.expected(), c.onTime(), c.late(), c.missing(), c.amended(),
                    c.days().stream().map(d -> new DayView(d.date(), d.status())).toList());
        }
    }
}
