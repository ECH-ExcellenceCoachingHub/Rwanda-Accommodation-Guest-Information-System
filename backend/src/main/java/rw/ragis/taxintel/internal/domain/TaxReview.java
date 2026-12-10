package rw.ragis.taxintel.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/** Human review of a business's figures for one month; its confirmed outcome is a verified finding. */
@Entity
@Table(schema = "tax_intel", name = "reviews")
public class TaxReview {

    public enum Status { OPEN, PROPOSED, CLOSED }

    public enum Outcome { NO_ISSUE, EXPLAINED, DISCREPANCY_CONFIRMED, REFERRED }

    @Id
    private UUID id;
    @Version
    private Long version;
    private String reference;
    @Column(name = "business_id")
    private UUID businessId;
    private String period;
    private String indicators;
    @Column(name = "derived_room_nights")
    private long derivedRoomNights;
    @Column(name = "reported_room_nights")
    private long reportedRoomNights;
    @Column(name = "reporting_coverage_pct")
    private int reportingCoveragePct;
    @Column(name = "declared_room_nights")
    private Long declaredRoomNights;
    @Column(name = "declaration_source")
    private String declarationSource;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_outcome")
    private Outcome proposedOutcome;
    @Enumerated(EnumType.STRING)
    private Outcome outcome;
    @Column(name = "opened_by")
    private String openedBy;
    @Column(name = "opened_at")
    private Instant openedAt;
    @Column(name = "proposed_by")
    private String proposedBy;
    @Column(name = "proposed_at")
    private Instant proposedAt;
    @Column(name = "closed_by")
    private String closedBy;
    @Column(name = "closed_at")
    private Instant closedAt;

    protected TaxReview() {
    }

    public TaxReview(UUID id, String reference, UUID businessId, String period, String indicators, long derived,
                     long reported, int coveragePct, Long declared, String declarationSource, String actor) {
        this.id = id;
        this.reference = reference;
        this.businessId = businessId;
        this.period = period;
        this.indicators = indicators;
        this.derivedRoomNights = derived;
        this.reportedRoomNights = reported;
        this.reportingCoveragePct = coveragePct;
        this.declaredRoomNights = declared;
        this.declarationSource = declarationSource;
        this.status = Status.OPEN;
        this.openedBy = actor;
        this.openedAt = Instant.now();
    }

    public void propose(Outcome o, String actor) {
        this.proposedOutcome = o;
        this.proposedBy = actor;
        this.proposedAt = Instant.now();
        this.status = Status.PROPOSED;
    }

    public void close(Outcome o, String actor) {
        this.outcome = o;
        this.closedBy = actor;
        this.closedAt = Instant.now();
        this.status = Status.CLOSED;
    }

    public UUID getId() { return id; }
    public Long getVersion() { return version; }
    public String getReference() { return reference; }
    public UUID getBusinessId() { return businessId; }
    public String getPeriod() { return period; }
    public String getIndicators() { return indicators; }
    public long getDerivedRoomNights() { return derivedRoomNights; }
    public long getReportedRoomNights() { return reportedRoomNights; }
    public int getReportingCoveragePct() { return reportingCoveragePct; }
    public Long getDeclaredRoomNights() { return declaredRoomNights; }
    public String getDeclarationSource() { return declarationSource; }
    public Status getStatus() { return status; }
    public Outcome getProposedOutcome() { return proposedOutcome; }
    public Outcome getOutcome() { return outcome; }
    public String getProposedBy() { return proposedBy; }
    public Instant getOpenedAt() { return openedAt; }
    public Instant getProposedAt() { return proposedAt; }
    public Instant getClosedAt() { return closedAt; }
}
