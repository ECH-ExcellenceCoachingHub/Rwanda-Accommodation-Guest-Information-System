package rw.ragis.exchange.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** A decision on a request (approve, reject, or the requester's withdrawal); append-only. */
@Entity
@Table(schema = "institutional", name = "information_request_decisions")
public class RequestDecision extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "request_id")
    private UUID requestId;
    private String decision;
    private String note;
    @Column(name = "decided_by")
    private String decidedBy;
    @Column(name = "decided_by_username")
    private String decidedByUsername;
    @Column(name = "decided_at")
    private Instant decidedAt;

    protected RequestDecision() {
    }

    public RequestDecision(UUID requestId, String decision, String note, String actor, String username) {
        this.id = Ids.newId();
        this.requestId = requestId;
        this.decision = decision;
        this.note = note;
        this.decidedBy = actor;
        this.decidedByUsername = username;
        this.decidedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    public String getDecision() {
        return decision;
    }

    public String getNote() {
        return note;
    }

    public String getDecidedByUsername() {
        return decidedByUsername;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
