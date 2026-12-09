package vn.edu.fpt.campusstay.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import vn.edu.fpt.campusstay.common.AuditedEntity;

import java.math.BigDecimal;

@Entity
@Table(name = "room_types")
public class RoomType extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String name;
    private int capacity;
    private boolean hasAirConditioner;
    private String description;
    @Column(name = "elec_quota_kwh_per_bed_month")
    private BigDecimal elecQuotaKwhPerBedMonth;
    @Column(name = "water_quota_m3_per_bed_month")
    private BigDecimal waterQuotaM3PerBedMonth;
    private boolean active = true;

    protected RoomType() {}

    RoomType(RoomTypeController.RoomTypeRequest r) {
        capacity = r.capacity();
        apply(r);
    }

    /** Everything except capacity, which the service guards separately. */
    void apply(RoomTypeController.RoomTypeRequest r) {
        code = r.code();
        name = r.name();
        hasAirConditioner = Boolean.TRUE.equals(r.hasAirConditioner());
        description = r.description();
        elecQuotaKwhPerBedMonth = r.elecQuotaKwhPerBedMonth();
        waterQuotaM3PerBedMonth = r.waterQuotaM3PerBedMonth();
        active = r.active() == null || r.active();
    }

    void setCapacity(int capacity) { this.capacity = capacity; }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public int getCapacity() { return capacity; }
    public boolean isHasAirConditioner() { return hasAirConditioner; }
    public String getDescription() { return description; }
    public BigDecimal getElecQuotaKwhPerBedMonth() { return elecQuotaKwhPerBedMonth; }
    public BigDecimal getWaterQuotaM3PerBedMonth() { return waterQuotaM3PerBedMonth; }
    public boolean isActive() { return active; }
}
