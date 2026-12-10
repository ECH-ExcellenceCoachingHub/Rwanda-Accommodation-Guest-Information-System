package rw.ragis.reporting.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** The figures of one submission or amendment of a daily report (append-only). */
@Entity
@Table(schema = "reporting", name = "daily_report_revisions")
public class DailyReportRevision extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "report_id")
    private UUID reportId;
    private int revision;
    @Column(name = "new_registrations")
    private int newRegistrations;
    @Column(name = "check_ins")
    private int checkIns;
    @Column(name = "check_outs")
    private int checkOuts;
    @Column(name = "active_stays")
    private int activeStays;
    @Column(name = "occupied_rooms")
    private int occupiedRooms;
    @Column(name = "available_rooms")
    private int availableRooms;
    @Column(name = "room_nights")
    private int roomNights;
    @Column(name = "cancelled_stays")
    private int cancelledStays;
    private int corrections;
    @Column(name = "outstanding_verifications")
    private int outstandingVerifications;
    private String note;
    @Column(name = "submitted_by")
    private String submittedBy;
    @Column(name = "submitted_at")
    private Instant submittedAt;

    protected DailyReportRevision() {
    }

    public DailyReportRevision(UUID reportId, int revision, int[] figures, String note, String actor) {
        this.id = Ids.newId();
        this.reportId = reportId;
        this.revision = revision;
        this.newRegistrations = figures[0];
        this.checkIns = figures[1];
        this.checkOuts = figures[2];
        this.activeStays = figures[3];
        this.occupiedRooms = figures[4];
        this.availableRooms = figures[5];
        this.roomNights = figures[6];
        this.cancelledStays = figures[7];
        this.corrections = figures[8];
        this.outstandingVerifications = figures[9];
        this.note = note;
        this.submittedBy = actor;
        this.submittedAt = Instant.now();
    }

    /** Figures in the fixed order used by {@code Figures.toArray()}. */
    public int[] figures() {
        return new int[] {newRegistrations, checkIns, checkOuts, activeStays, occupiedRooms, availableRooms, roomNights,
                cancelledStays, corrections, outstandingVerifications};
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getReportId() {
        return reportId;
    }

    public int getRevision() {
        return revision;
    }

    public String getNote() {
        return note;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }
}
