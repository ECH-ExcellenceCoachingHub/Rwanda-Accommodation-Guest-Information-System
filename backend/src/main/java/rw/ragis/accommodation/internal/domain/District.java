package rw.ragis.accommodation.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(schema = "accommodation", name = "districts")
public class District {

    @Id
    private String code;
    private String name;
    @Column(name = "province_code")
    private String provinceCode;

    protected District() {
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getProvinceCode() {
        return provinceCode;
    }
}
