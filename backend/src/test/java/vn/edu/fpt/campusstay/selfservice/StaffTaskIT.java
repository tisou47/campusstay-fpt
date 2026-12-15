package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 7: staff tasks. */
class StaffTaskIT extends SelfServiceTestBase {

    @Autowired StaffTaskService tasks;
    @Autowired TransactionTemplate tx;

    long room;
    long bookingId;

    void setUp() {
        room = room(r4, "101", Gender.MALE);
        bookingId = booking(student("SE130001", Gender.MALE), bed(room, "B1"), fall, "CHECKED_IN");
    }

    Map<String, Object> task(long id) {
        return jdbc.sql("SELECT status, done_by, inspected_at, door_code_changed_at FROM staff_tasks WHERE id = ?").param(id)
                .query().singleRow();
    }

    /** Runs as a staff user with the given id, as the HTTP layer would. */
    void asStaff(long userId, Runnable r) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(String.valueOf(userId)).build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(jwt, null,
                List.of(new SimpleGrantedAuthority("ROLE_DORM_STAFF"))));
        try {
            tx.executeWithoutResult(s -> r.run());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // R5: TC-130
    @Test
    void doorCodeTaskOncePerRoom() {
        setUp();
        tx.executeWithoutResult(s -> {
            tasks.openDoorCode(room, bookingId);
            tasks.openDoorCode(room, null);
        });
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'DOOR_CODE' AND room_id = ?", room)).isEqualTo(1);
        assertThat(jdbc.sql("SELECT due_at FROM staff_tasks").query(java.sql.Timestamp.class).single().toInstant())
                .isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    // R5: TC-131
    @Test
    void roomCheckClosesWhenBothDone_inEitherOrder() {
        setUp();
        long first = tx.execute(s -> tasks.openRoomCheck(room, bookingId));
        asStaff(77, () -> tasks.markInspected(bookingId));
        assertThat(task(first)).containsEntry("status", "OPEN");
        asStaff(77, () -> tasks.markDoorCodeChanged(room));
        assertThat(task(first)).containsEntry("status", "DONE").containsEntry("done_by", 77L);

        long other = booking(student("SE130002", Gender.MALE), bed(room, "B2"), fall, "CHECKED_IN");
        long second = tx.execute(s -> tasks.openRoomCheck(room, other));
        asStaff(78, () -> tasks.markDoorCodeChanged(room));
        assertThat(task(second)).containsEntry("status", "OPEN");
        asStaff(78, () -> tasks.markInspected(other));
        assertThat(task(second)).containsEntry("status", "DONE").containsEntry("done_by", 78L);
    }

    // R5: TC-133
    @Test
    void overdue_filters_permissions() throws Exception {
        setUp();
        long otherBuilding = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_B', 'Tòa B') RETURNING id")
                .query(Long.class).single();
        long roomB = jdbc.sql("""
                        INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                        VALUES (?, ?, 1, '201', 'MALE') RETURNING id""").params(otherBuilding, r4).query(Long.class).single();
        tx.executeWithoutResult(s -> tasks.openRoomCheck(room, bookingId));
        clock.set(NOW.plus(Duration.ofHours(20)));
        tx.executeWithoutResult(s -> tasks.openDoorCode(roomB, null));
        clock.set(NOW.plus(Duration.ofHours(25)));

        assertThat(tasks.overdueCount()).isEqualTo(1);
        call(staff, "GET", "/admin/tasks", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("ROOM_CHECK"))
                .andExpect(jsonPath("$[0].overdue").value(true))
                .andExpect(jsonPath("$[0].studentCode").value("SE130001"))
                .andExpect(jsonPath("$[0].roomLabel").value("DOM_A-101"))
                .andExpect(jsonPath("$[1].overdue").value(false));
        call(accountant, "GET", "/admin/tasks?buildingId=" + otherBuilding, null)
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].type").value("DOOR_CODE"));
        call(staff, "GET", "/admin/tasks?type=ROOM_CHECK", null).andExpect(jsonPath("$.length()").value(1));
        call(staff, "GET", "/admin/tasks?overdue=true", null).andExpect(jsonPath("$.length()").value(1));
        long id = jdbc.sql("SELECT id FROM staff_tasks WHERE type = 'DOOR_CODE'").query(Long.class).single();
        call(staff, "GET", "/admin/tasks/" + id, null).andExpect(status().isOk()).andExpect(jsonPath("$.roomId").value(roomB));
        long s = student("SE130009", Gender.MALE);
        call(token(s), "GET", "/admin/tasks", null).andExpect(status().isForbidden());
    }

    @Test
    void newSettingsWithDefaults() throws Exception {
        call(manager, "GET", "/admin/settings", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key == 'CHECKIN_REPORT_HOURS')].value").value(24))
                .andExpect(jsonPath("$[?(@.key == 'MIN_OVERVIEW_PHOTOS')].value").value(2))
                .andExpect(jsonPath("$[?(@.key == 'CAPTURE_TOKEN_MINUTES')].value").value(5))
                .andExpect(jsonPath("$[?(@.key == 'CHECKOUT_TASK_HOURS')].value").value(24))
                .andExpect(jsonPath("$[?(@.key == 'DISPUTE_HOURS')].value").value(72))
                .andExpect(jsonPath("$[?(@.key == 'DISPUTE_HOURS')].group").value("SELF_SERVICE"));
    }
}
