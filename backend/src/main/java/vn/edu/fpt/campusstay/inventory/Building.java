package vn.edu.fpt.campusstay.inventory;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import vn.edu.fpt.campusstay.common.AuditedEntity;

@Entity
@Table(name = "buildings")
public class Building extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String name;
    private String note;
    private boolean active = true;

    protected Building() {}

    Building(BuildingController.BuildingRequest r) {
        apply(r);
    }

    void apply(BuildingController.BuildingRequest r) {
        code = r.code();
        name = r.name();
        note = r.note();
        active = r.active() == null || r.active();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getNote() { return note; }
    public boolean isActive() { return active; }
}
