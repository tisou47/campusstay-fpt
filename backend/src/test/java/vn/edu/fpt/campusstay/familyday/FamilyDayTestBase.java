package vn.edu.fpt.campusstay.familyday;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Instant;
import java.util.List;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Two buildings; the day under test is 2026-12-12 (Vietnam), slots 09:00-11:00 (3 places) and 14:00-16:00 (10). */
abstract class FamilyDayTestBase extends OperationsTestBase {

    static final String ADMIN = "/admin/family-days";
    static final String ME = "/me/family-days";
    static final Instant NINE = Instant.parse("2026-12-12T02:00:00Z");
    static final Instant ELEVEN = Instant.parse("2026-12-12T04:00:00Z");
    static final String SLOTS = """
            [{"startsAt":"14:00","endsAt":"16:00","capacity":10},{"startsAt":"09:00","endsAt":"11:00","capacity":3}]""";

    long buildingB;
    long roomA;
    long roomB;

    @BeforeEach
    void buildings() {
        buildingB = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_B', 'Tòa B') RETURNING id").query(Long.class).single();
        roomA = room(r4, "101", Gender.MALE);
        roomB = room(r4, "102", Gender.MALE);
        jdbc.sql("UPDATE rooms SET building_id = ? WHERE id = ?").params(buildingB, roomB).update();
    }

    long living(String code, long roomId) {
        long s = student(code, Gender.MALE);
        long bed = jdbc.sql("SELECT min(b.id) FROM bed_spaces b WHERE b.room_id = ? AND NOT EXISTS (SELECT 1 FROM bookings k WHERE k.bed_space_id = b.id)")
                .param(roomId).query(Long.class).single();
        booking(s, bed, fall, "CHECKED_IN");
        return s;
    }

    String day(String slots, String closesAt) {
        return """
                {"title":" Ngày gia đình ","area":"Sảnh tòa A","note":"","buildingIds":[%d],"heldOn":"2026-12-12",
                 "registrationClosesAt":"%s","maxGuests":2,"slots":%s}""".formatted(buildingA, closesAt, slots);
    }

    ResultActions publish(String json) throws Exception {
        return call(manager, "POST", ADMIN, json);
    }

    long published() throws Exception {
        return id(publish(day(SLOTS, "2026-12-11T10:00:00Z")).andExpect(status().isCreated()));
    }

    /** The slot of the day that starts first (0) or second (1). */
    long slot(long dayId, int n) {
        return jdbc.sql("SELECT id FROM family_day_slots WHERE family_day_id = ? ORDER BY starts_at").param(dayId)
                .query(Long.class).list().get(n);
    }

    static String guest(String name, int born) {
        return "{\"fullName\":\"" + name + "\",\"relationship\":\"Người thân\",\"birthYear\":" + born + "}";
    }

    ResultActions register(long student, long dayId, long slotId, String... guests) throws Exception {
        return call(token(student), "POST", ME + "/" + dayId + "/registration",
                "{\"slotId\":" + slotId + ",\"guests\":[" + String.join(",", guests) + "]}");
    }

    List<Long> guestIds(long student) {
        return jdbc.sql("""
                        SELECT g.id FROM family_day_guests g JOIN family_day_registrations r ON r.id = g.registration_id
                        WHERE r.student_id = ? AND r.cancelled_at IS NULL ORDER BY g.id""")
                .param(student).query(Long.class).list();
    }

    ResultActions desk(String token, long guestId, String action) throws Exception {
        return call(token, "POST", "/admin/family-day-guests/" + guestId + "/" + action,
                action.equals("check-in") ? "{\"identityChecked\":true}" : null);
    }

    ResultActions desk(long guestId, String action) throws Exception {
        return desk(staff, guestId, action);
    }
}
