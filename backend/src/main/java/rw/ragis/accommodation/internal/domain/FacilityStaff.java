package rw.ragis.accommodation.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import rw.ragis.shared.Ids;

/**
 * Assignment of a hotel user (by OIDC subject) to a facility. This is the attribute that scopes
 * every hotel user's access: no assignment, no access. Revocation keeps the record.
 */
@Entity
@Table(schema = "accommodation", name = "facility_users")
public class FacilityStaff {

    @Id
    private UUID id;
    @Version
    private Long version;
    @Column(name = "facility_id")
    private UUID facilityId;
    @Column(name = "user_subject")
    private String userSubject;
    @Column(name = "display_name")
    private String displayName;
    @Enumerated(EnumType.STRING)
    @Column(name = "facility_role")
    private FacilityRole facilityRole;
    private boolean active;
    @Column(name = "granted_by")
    private String grantedBy;
    @Column(name = "granted_at")
    private Instant grantedAt;
    @Column(name = "revoked_by")
    private String revokedBy;
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected FacilityStaff() {
    }

    public FacilityStaff(UUID facilityId, String userSubject, String displayName, FacilityRole role, String actor) {
        this.id = Ids.newId();
        this.facilityId = facilityId;
        this.userSubject = userSubject;
        this.displayName = displayName;
        this.facilityRole = role;
        this.active = true;
        this.grantedBy = actor;
        this.grantedAt = Instant.now();
    }

    public void revoke(String actor) {
        this.active = false;
        this.revokedBy = actor;
        this.revokedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public String getUserSubject() {
        return userSubject;
    }

    public String getDisplayName() {
        return displayName;
    }

    public FacilityRole getFacilityRole() {
        return facilityRole;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getGrantedAt() {
        return grantedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
