package vn.edu.fpt.campusstay.inventory;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import vn.edu.fpt.campusstay.common.AuditedEntity;

@Entity
@Table(name = "bed_spaces")
public class BedSpace extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long roomId;
    private String label;
    @Enumerated(EnumType.STRING)
    private BedStatus status = BedStatus.ACTIVE;
    private String note;

    protected BedSpace() {}

    BedSpace(long roomId, int number) {
        this.roomId = roomId;
        this.label = "B" + number;
    }

    /** Beds are labelled B1..Bn; the number orders them and decides which go when a room shrinks. */
    int number() {
        return Integer.parseInt(label.substring(1));
    }

    void update(BedStatus status, String note) {
        this.status = status;
        this.note = note;
    }

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public String getLabel() { return label; }
    public BedStatus getStatus() { return status; }
    public String getNote() { return note; }
}
