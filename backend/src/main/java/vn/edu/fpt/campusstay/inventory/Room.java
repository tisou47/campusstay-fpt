package vn.edu.fpt.campusstay.inventory;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import vn.edu.fpt.campusstay.common.AuditedEntity;
import vn.edu.fpt.campusstay.common.Gender;

@Entity
@Table(name = "rooms")
public class Room extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long buildingId;
    private Long roomTypeId;
    private int floor;
    private String roomNumber;
    @Enumerated(EnumType.STRING)
    private Gender gender;
    @Enumerated(EnumType.STRING)
    private RoomStatus status = RoomStatus.ACTIVE;
    private String note;

    protected Room() {}

    Room(long buildingId, long roomTypeId, int floor, String roomNumber, Gender gender, RoomStatus status, String note) {
        this.buildingId = buildingId;
        update(roomTypeId, floor, roomNumber, gender, status, note);
    }

    void update(long roomTypeId, int floor, String roomNumber, Gender gender, RoomStatus status, String note) {
        this.roomTypeId = roomTypeId;
        this.floor = floor;
        this.roomNumber = roomNumber;
        this.gender = gender;
        this.status = status == null ? RoomStatus.ACTIVE : status;
        this.note = note;
    }

    public Long getId() { return id; }
    public Long getBuildingId() { return buildingId; }
    public Long getRoomTypeId() { return roomTypeId; }
    public int getFloor() { return floor; }
    public String getRoomNumber() { return roomNumber; }
    public Gender getGender() { return gender; }
    public RoomStatus getStatus() { return status; }
    public String getNote() { return note; }
}
