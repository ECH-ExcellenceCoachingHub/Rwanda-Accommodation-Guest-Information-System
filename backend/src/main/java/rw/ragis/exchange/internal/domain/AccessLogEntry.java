package rw.ragis.exchange.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** One delivery of approved data to the requester; append-only. */
@Entity
@Table(schema = "institutional", name = "information_access_log")
public class AccessLogEntry extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "request_id")
    private UUID requestId;
    @Column(name = "accessed_by")
    private String accessedBy;
    @Column(name = "accessed_by_username")
    private String accessedByUsername;
    @Column(name = "accessed_at")
    private Instant accessedAt;
    @Column(name = "records_returned")
    private int recordsReturned;

    protected AccessLogEntry() {
    }

    public AccessLogEntry(UUID requestId, String actor, String username, int recordsReturned) {
        this.id = Ids.newId();
        this.requestId = requestId;
        this.accessedBy = actor;
        this.accessedByUsername = username;
        this.accessedAt = Instant.now();
        this.recordsReturned = recordsReturned;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public String getAccessedByUsername() {
        return accessedByUsername;
    }

    public Instant getAccessedAt() {
        return accessedAt;
    }

    public int getRecordsReturned() {
        return recordsReturned;
    }
}
