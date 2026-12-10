package rw.ragis.accommodation.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(schema = "accommodation", name = "facility_categories")
public class FacilityCategory {

    @Id
    private String code;
    private String name;
    private String description;
    private boolean active;
    @Column(name = "display_order")
    private int displayOrder;

    protected FacilityCategory() {
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public boolean isActive() {
        return active;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }
}
