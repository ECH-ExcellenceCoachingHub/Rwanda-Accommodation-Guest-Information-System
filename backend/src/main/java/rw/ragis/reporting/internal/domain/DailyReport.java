package rw.ragis.reporting.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import rw.ragis.shared.Ids;

/** A facility's report for one day: the current revision and when it was submitted. */
@Entity
@Table(schema = "reporting", name = "daily_reports")
public class DailyReport {

    public enum Status { SUBMITTED, AMENDED }

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "report_date")
    private LocalDate reportDate;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(name = "current_revision")
    private int currentRevision;
    @Column(name = "first_submitted_at")
    private Instant firstSubmittedAt;
    @Column(name = "first_submitted_by")
    private String firstSubmittedBy;
    @Column(name = "submitted_late")
    private boolean submittedLate;
    @Column(name = "last_submitted_at")
    private Instant lastSubmittedAt;

    protected DailyReport() {
    }

    public DailyReport(UUID facilityId, LocalDate reportDate, boolean late, String actor) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.reportDate = reportDate;
        this.status = Status.SUBMITTED;
        this.currentRevision = 1;
        this.firstSubmittedAt = Instant.now();
        this.firstSubmittedBy = actor;
        this.submittedLate = late;
        this.lastSubmittedAt = firstSubmittedAt;
    }

    public int amend() {
        this.currentRevision++;
        this.status = Status.AMENDED;
        this.lastSubmittedAt = Instant.now();
        return currentRevision;
    }

    public UUID getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public LocalDate getReportDate() {
        return reportDate;
    }

    public Status getStatus() {
        return status;
    }

    public int getCurrentRevision() {
        return currentRevision;
    }

    public Instant getFirstSubmittedAt() {
        return firstSubmittedAt;
    }

    public boolean isSubmittedLate() {
        return submittedLate;
    }

    public Instant getLastSubmittedAt() {
        return lastSubmittedAt;
    }
}
