package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.BeforeEach;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.selfservice.SelfServiceTestBase;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Maintenance tests: two R4 rooms of DOM_A (101, 102) on the operations fixtures. */
abstract class MaintenanceTestBase extends SelfServiceTestBase {

    protected static final String ME = "/me/maintenance-requests";
    protected static final String ADMIN = "/admin/maintenance-requests";

    protected long room101;
    protected long room102;
    private int nextBed;

    @BeforeEach
    void maintenanceRooms() {
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
        nextBed = 0;
    }

    /** A student checked in (Fall 2026) on the next free bed of {@code roomId}; returns the student id. */
    protected long livingStudent(String code, long roomId) {
        long s = student(code, Gender.MALE);
        booking(s, freeBed(roomId), fall, "CHECKED_IN");
        return s;
    }

    protected long freeBed(long roomId) {
        return jdbc.sql("""
                        SELECT b.id FROM bed_spaces b WHERE b.room_id = ?
                          AND NOT EXISTS (SELECT 1 FROM bookings k WHERE k.bed_space_id = b.id
                                          AND k.status IN ('ASSIGNED', 'CHECKED_IN', 'OVERSTAY'))
                        ORDER BY b.label LIMIT 1""")
                .param(roomId).query(Long.class).single();
    }

    protected long bookingOf(long studentId) {
        return jdbc.sql("SELECT id FROM bookings WHERE student_id = ? AND status IN ('CHECKED_IN', 'OVERSTAY')")
                .param(studentId).query(Long.class).single();
    }

    protected static String body(String category, String urgency, List<String> photoIds) {
        String photos = photoIds.stream().map(p -> "\"" + p + "\"").collect(Collectors.joining(",", "[", "]"));
        return """
                {"category":"%s","description":"Vòi rò nước","urgency":"%s","staffMayEnter":true,"photoIds":%s}"""
                .formatted(category, urgency, photos);
    }

    /** A new ticket by {@code studentId}; returns its id. */
    protected long newRequest(long studentId, String json) throws Exception {
        return ((Number) read(call(token(studentId), "POST", ME, json).andExpect(status().isCreated()), "$.request.id"))
                .longValue();
    }

    protected long newRequest(long studentId) throws Exception {
        return newRequest(studentId, body("PLUMBING", "NORMAL", List.of()));
    }

    protected record Staff(long id, String token) {}

    /** A fresh staff account with {@code role}: its user id and Authorization header. */
    protected Staff staffUser(Role role) {
        UserAccount u = users.save(new UserAccount(UUID.randomUUID() + "@fpt.edu.vn", null, Set.of(role)));
        return new Staff(u.getId(), "Bearer " + jwtService.issue(u).token());
    }

    protected long notifications(long studentId) {
        return count("SELECT count(*) FROM notifications WHERE student_id = ?", studentId);
    }

    protected String statusOf(long requestId) {
        return jdbc.sql("SELECT status FROM maintenance_requests WHERE id = ?").param(requestId).query(String.class).single();
    }
}
