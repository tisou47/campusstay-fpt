package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccount;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ticket queue tests: two buildings, a student living in DOM_A 101, and staff placed by building and shift. */
abstract class TicketQueueTestBase extends MaintenanceTestBase {

    static final String STAFFING = "/admin/staffing";
    static final String MORNING = "[{\"weekday\":3,\"startsAt\":\"08:00\",\"endsAt\":\"16:00\"}]";
    static final String AFTERNOON = "[{\"weekday\":3,\"startsAt\":\"14:00\",\"endsAt\":\"22:00\"}]";

    @Autowired TicketQueue queue;
    @Autowired MaintenanceService service;

    long buildingB;
    long roomB;
    long student;
    String admin;

    @BeforeEach
    void twoBuildings() {
        buildingB = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_B', 'Tòa B') RETURNING id").query(Long.class).single();
        roomB = jdbc.sql("""
                        INSERT INTO rooms (building_id, room_type_id, room_number, floor, gender) VALUES (?, ?, '201', 2, 'MALE') RETURNING id""")
                .params(buildingB, r4).query(Long.class).single();
        jdbc.sql("INSERT INTO bed_spaces (room_id, label) SELECT ?, 'B' || g FROM generate_series(1, 4) g").param(roomB).update();
        student = livingStudent("SE300001", room101);
        admin = bearer(Role.SUPER_ADMIN);
    }

    /** A staff account in {@code buildings} with the template {@code shifts}. */
    Staff worker(String shifts, long... buildings) throws Exception {
        return worker(Role.DORM_STAFF, shifts, buildings);
    }

    Staff worker(Role role, String shifts, long... buildings) throws Exception {
        UserAccount u = new UserAccount(UUID.randomUUID() + "@fpt.edu.vn", null, Set.of(role));
        users.save(u);
        StringBuilder ids = new StringBuilder();
        for (long b : buildings) {
            ids.append(ids.isEmpty() ? "" : ",").append(b);
        }
        call(manager, "PUT", STAFFING + "/" + u.getId() + "/buildings", "{\"buildingIds\":[" + ids + "]}").andExpect(status().isNoContent());
        call(manager, "PUT", STAFFING + "/" + u.getId() + "/template", "{\"shifts\":" + shifts + "}").andExpect(status().isNoContent());
        return new Staff(u.getId(), "Bearer " + jwtService.issue(u).token());
    }

    Long holder(long ticket) {
        return jdbc.sql("SELECT assignee_id FROM maintenance_requests WHERE id = ?").param(ticket).query(Long.class).optional().orElse(null);
    }

    List<String> kinds(long ticket) {
        return jdbc.sql("SELECT kind FROM maintenance_request_events WHERE request_id = ? ORDER BY id").param(ticket).query(String.class).list();
    }

    /** A ticket of {@code roomId} in {@code status}, held by {@code holder}. */
    long ticket(long roomId, String status, Long holder, String urgency, Instant created) {
        return jdbc.sql("""
                        INSERT INTO maintenance_requests (room_id, category, urgency, description, staff_may_enter, created_at, status, assignee_id)
                        VALUES (?, 'OTHER', ?, 'Hỏng', FALSE, ?, ?, ?) RETURNING id""")
                .params(roomId, urgency, ts(created), status, holder).query(Long.class).single();
    }

    int run() {
        return queue.assignWaiting(clock.instant());
    }

    ResultActions transfer(String token, long from, Long to) throws Exception {
        return call(token, "POST", STAFFING + "/" + from + "/tickets/transfer", "{\"toUserId\":" + to + "}");
    }

}
