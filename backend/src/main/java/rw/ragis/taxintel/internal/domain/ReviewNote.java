package rw.ragis.taxintel.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;
import rw.ragis.shared.persistence.AssignedIdEntity;

/** A note, proposal or decision text on a review (append-only). */
@Entity
@Table(schema = "tax_intel", name = "review_notes")
public class ReviewNote extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "review_id")
    private UUID reviewId;
    private String kind;
    private String body;
    private String author;
    @Column(name = "author_username")
    private String authorUsername;
    @Column(name = "created_at")
    private Instant createdAt;

    protected ReviewNote() {
    }

    public ReviewNote(UUID reviewId, String kind, String body, String author, String authorUsername) {
        this.id = Ids.newId();
        this.reviewId = reviewId;
        this.kind = kind;
        this.body = body;
        this.author = author;
        this.authorUsername = authorUsername;
        this.createdAt = Instant.now();
    }

    @Override
    public UUID getId() { return id; }
    public String getKind() { return kind; }
    public String getBody() { return body; }
    public String getAuthorUsername() { return authorUsername; }
    public Instant getCreatedAt() { return createdAt; }
}
