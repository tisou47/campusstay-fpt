package vn.edu.fpt.campusstay.operations;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 9 §9 test 7: each count is the length of the screen it opens (same service, same query). */
class DashboardTodoIT extends OperationsTestBase {

    long count(String body, String key) {
        List<Number> n = JsonPath.read(body, "$[?(@.key == '" + key + "')].count");
        assertThat(n).hasSize(1);
        return n.getFirst().longValue();
    }

    String todo() throws Exception {
        return call(staff, "GET", "/dashboard/todo", null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    int listSize(String path) throws Exception {
        return JsonPath.<List<Object>>read(call(manager, "GET", path, null).andReturn().getResponse().getContentAsString(), "$").size();
    }

    @Test
    void eachCountMatchesItsScreen() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        booking(student("SE180001", Gender.MALE), bed(room, "B1"), spring, "ASSIGNED");
        booking(student("SE180002", Gender.MALE), bed(room, "B2"), spring, "ASSIGNED");
        booking(student("SE180003", Gender.MALE, "RESERVED"), bed(room, "B3"), fall, "CHECKED_IN");
        long waiting = student("SE180004", Gender.MALE);
        jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', 'PAID_WAITING_ALLOCATION', ?, ?)""")
                .params(waiting, spring, r4, ts(NOW), ts(NOW)).update();
        jdbc.sql("UPDATE academic_terms SET renewal_close_at = ? WHERE id = ?").params(ts(NOW.plusSeconds(86_400)), spring).update();
        jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, 'DAMAGE', 100000, 0, 'UNPAID', ?, ?), (?, ?, 'DAMAGE', 100000, 0, 'UNPAID', ?, ?)""")
                .params(waiting, fall, ts(NOW.minusSeconds(60)), ts(NOW), waiting, fall, ts(NOW.plusSeconds(86_400)), ts(NOW))
                .update();

        String body = todo();
        assertThat(count(body, "UPCOMING_NO_SHOW")).isEqualTo(listSize("/admin/upcoming-no-shows")).isEqualTo(2);
        assertThat(count(body, "FORCED_CHECKOUT")).isEqualTo(listSize("/admin/forced-checkouts")).isEqualTo(1);
        assertThat(count(body, "CHECK_IN_TODAY")).isZero();
        assertThat(count(body, "WAITING_ALLOCATION")).isZero(); // renewal window still open
        assertThat(count(body, "OVERDUE_INVOICES")).isEqualTo(1);
        assertThat(JsonPath.<List<String>>read(body, "$[?(@.key == 'UPCOMING_NO_SHOW')].link")).containsExactly("/front-desk?tab=no-show");

        // Two days later: Spring's check-in window (3 days before the start) is open, the renewal window closed,
        // the second invoice is overdue.
        clock.set(Instant.parse("2027-01-02T03:00:00Z"));
        body = todo();
        assertThat(count(body, "CHECK_IN_TODAY")).isEqualTo(2);
        assertThat(JsonPath.<List<String>>read(body, "$[?(@.key == 'CHECK_IN_TODAY')].link"))
                .containsExactly("/terms/" + spring + "?tab=occupancy");
        assertThat(count(body, "WAITING_ALLOCATION")).isEqualTo(1);
        assertThat(count(body, "OVERDUE_INVOICES")).isEqualTo(2);
    }

    // ---------------------------------------------------------------- lát 24: utility by term (plan ruling 6)

    String utilityLabel(String body) {
        return JsonPath.<List<String>>read(body, "$[?(@.key == 'UTILITY_UNISSUED')].label").getFirst();
    }

    void fallLived() {
        booking(student("SE180001", Gender.MALE), bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
    }

    @Test
    void utility_lastMonthNotEnded_zero() throws Exception {
        fallLived();
        String body = todo();
        assertThat(count(body, "UTILITY_UNISSUED")).isZero();
        assertThat(utilityLabel(body)).isEqualTo("Điện nước kỳ học chưa phát hành");
    }

    @Test
    void utility_termEnded_one() throws Exception {
        fallLived();
        clock.set(Instant.parse("2027-01-01T03:00:00Z"));
        String body = todo();
        assertThat(count(body, "UTILITY_UNISSUED")).isEqualTo(1);
        assertThat(utilityLabel(body)).isEqualTo("Điện nước kỳ FALL2026 chưa phát hành");
        assertThat(JsonPath.<List<String>>read(body, "$[?(@.key == 'UTILITY_UNISSUED')].link")).containsExactly("/utility-periods");
    }

    @Test
    void utility_runIssued_zero() throws Exception {
        fallLived();
        jdbc.sql("INSERT INTO utility_runs (term_id, status, created_at) VALUES (?, 'ISSUED', now())").param(fall).update();
        clock.set(Instant.parse("2027-01-01T03:00:00Z"));
        assertThat(count(todo(), "UTILITY_UNISSUED")).isZero();
    }

    @Test
    void utility_emptyTerm_notListed() throws Exception {
        fallLived();
        booking(student("SE180002", Gender.MALE), bed(room(r4, "102", Gender.MALE), "B1"), spring, "ASSIGNED");
        jdbc.sql("INSERT INTO utility_runs (term_id, status, created_at) VALUES (?, 'ISSUED', now())").param(fall).update();
        clock.set(Instant.parse("2027-05-01T03:00:00Z"));
        assertThat(count(todo(), "UTILITY_UNISSUED")).isZero();
    }

    /** Slice 13 spec 7: one overdue task, one still in time; the card opens the task list filtered to overdue. */
    @Test
    void overdueStaffTasks() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        jdbc.sql("""
                        INSERT INTO staff_tasks (type, room_id, due_at, created_at)
                        VALUES ('ROOM_CHECK', ?, ?, ?), ('ROOM_CHECK', ?, ?, ?)""")
                .params(room, ts(NOW.minusSeconds(60)), ts(NOW), room, ts(NOW.plusSeconds(3600)), ts(NOW)).update();
        String body = todo();
        assertThat(count(body, "STAFF_TASKS_OVERDUE")).isEqualTo(1);
        assertThat(JsonPath.<List<String>>read(body, "$[?(@.key == 'STAFF_TASKS_OVERDUE')].label")).containsExactly("Việc quá hạn");
        assertThat(JsonPath.<List<String>>read(body, "$[?(@.key == 'STAFF_TASKS_OVERDUE')].link"))
                .containsExactly("/tasks?overdue=true");
    }
}
