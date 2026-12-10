package rw.ragis.shared.persistence;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * For entities with application-assigned UUIDs and no version column: tells Spring Data whether to
 * INSERT (persist) or UPDATE (merge), avoiding a SELECT before every insert.
 */
@MappedSuperclass
public abstract class AssignedIdEntity implements Persistable<UUID> {

    @Transient
    private boolean persisted;

    @PostLoad
    @PostPersist
    void markPersisted() {
        this.persisted = true;
    }

    @Override
    public boolean isNew() {
        return !persisted;
    }
}
