package rw.ragis.accommodation.internal.domain;

import rw.ragis.shared.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;

/** A user entitled to act for a business, e.g. to register additional premises. */
@Entity
@Table(schema = "accommodation", name = "business_representatives")
public class BusinessRepresentative extends AssignedIdEntity {

    @Id
    private UUID id;
    @Column(name = "business_id")
    private UUID businessId;
    @Column(name = "user_subject")
    private String userSubject;
    private boolean active;
    @Column(name = "granted_at")
    private Instant grantedAt;
    @Column(name = "granted_by")
    private String grantedBy;

    protected BusinessRepresentative() {
    }

    public BusinessRepresentative(UUID businessId, String userSubject, String grantedBy) {
        this.id = Ids.newId();
        this.businessId = businessId;
        this.userSubject = userSubject;
        this.active = true;
        this.grantedAt = Instant.now();
        this.grantedBy = grantedBy;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public String getUserSubject() {
        return userSubject;
    }

    public boolean isActive() {
        return active;
    }
}
