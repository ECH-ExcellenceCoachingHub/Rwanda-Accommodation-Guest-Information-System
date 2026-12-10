package rw.ragis.accommodation.internal.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(schema = "accommodation", name = "provinces")
public class Province {

    @Id
    private String code;
    private String name;

    protected Province() {
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }
}
