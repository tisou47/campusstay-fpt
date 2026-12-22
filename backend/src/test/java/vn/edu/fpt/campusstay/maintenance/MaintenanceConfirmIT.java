package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MaintenanceConfirmIT extends MaintenanceTestBase {

    @Autowired JobRunner jobs;

    long a;
    Staff holder;

    /** A ticket of {@code a} in room 101, taken and marked fixed at NOW (deadline NOW + 3 days by default). */
    long resolved() throws Exception {
        long id = newRequest(a);
        call(holder.token(), "POST", ADMIN + "/" + id + "/take", null).andExpect(status().isOk());
        call(holder.token(), "POST", ADMIN + "/" + id + "/resolve", "{\"note\":\"Đã thay vòi\"}").andExpect(status().isOk());
        return id;
    }

    void setUp() {
        a = livingStudent("SE200001", room101);
        holder = staffUser(Role.DORM_STAFF);
    }

    void tickAt(Instant at) {
        clock.set(at);
        jobs.tick(at, true);
    }

    long autoClosedNotices() {
        return count("SELECT count(*) FROM notifications WHERE student_id = ? AND title LIKE '%đã đóng'", a);
    }

    @Test
    void reporterConfirms() throws Exception {
        setUp();
        long id = resolved();
        call(token(a), "POST", ME + "/" + id + "/confirm", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("CLOSED"))
                .andExpect(jsonPath("$.events[3].kind").value("CONFIRMED"));
        call(token(a), "POST", ME + "/" + id + "/confirm", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    @Test
    void reopenClearsDeadline() throws Exception {
        setUp();
        long id = resolved();
        call(token(a), "POST", ME + "/" + id + "/reopen", "{\"reason\":\"\"}").andExpect(status().isBadRequest());
        clock.set(NOW.plus(Duration.ofDays(4)));
        call(token(a), "POST", ME + "/" + id + "/reopen", "{\"reason\":\"Vòi vẫn rò\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.request.confirmBy").doesNotExist())
                .andExpect(jsonPath("$.request.assigneeId").value(holder.id()))
                .andExpect(jsonPath("$.events[3].kind").value("REOPENED"))
                .andExpect(jsonPath("$.events[3].note").value("Vòi vẫn rò"));
        call(holder.token(), "POST", ADMIN + "/" + id + "/resolve", "{\"note\":\"Thay lại\"}").andExpect(status().isOk());
    }

    @Test
    void roommateCannotConfirm() throws Exception {
        setUp();
        long b = livingStudent("SE200002", room101);
        long id = resolved();
        call(token(b), "POST", ME + "/" + id + "/confirm", null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_REPORTER"));
        call(token(b), "POST", ME + "/" + id + "/reopen", "{\"reason\":\"x\"}").andExpect(status().isForbidden());
    }

    @Test
    void leftStudentCannotConfirmButTicketAutoCloses() throws Exception {
        setUp();
        long id = resolved();
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE student_id = ?").param(a).update();
        call(token(a), "POST", ME + "/" + id + "/confirm", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_LIVING"));

        tickAt(NOW.plus(Duration.ofDays(3)).plusSeconds(1));
        assertThat(statusOf(id)).isEqualTo("CLOSED");
        assertThat(autoClosedNotices()).isEqualTo(1);
        call(token(a), "GET", ME + "/" + id, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.events[3].kind").value("AUTO_CLOSED"))
                .andExpect(jsonPath("$.events[3].actorLabel").value("Hệ thống"));
    }

    @Test
    void autoCloseIsIdempotent() throws Exception {
        setUp();
        long id = resolved();
        tickAt(NOW.plus(Duration.ofDays(3)).minusSeconds(60));
        assertThat(statusOf(id)).isEqualTo("RESOLVED");

        Instant after = NOW.plus(Duration.ofDays(3)).plusSeconds(60);
        tickAt(after);
        tickAt(after);
        assertThat(statusOf(id)).isEqualTo("CLOSED");
        assertThat(autoClosedNotices()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM maintenance_request_events WHERE request_id = ? AND kind = 'AUTO_CLOSED'", id))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'MAINTENANCE_CLOSED'")).isEqualTo(1);
    }

    @Test
    void deadlineFollowsSetting() throws Exception {
        setUp();
        setting(SettingKey.MAINTENANCE_CONFIRM_DAYS, "5");
        long id = resolved();
        Timestamp resolvedAt = jdbc.sql("SELECT resolved_at FROM maintenance_requests WHERE id = ?").param(id).query(Timestamp.class).single();
        Timestamp confirmBy = jdbc.sql("SELECT confirm_by FROM maintenance_requests WHERE id = ?").param(id).query(Timestamp.class).single();
        assertThat(Duration.between(resolvedAt.toInstant(), confirmBy.toInstant())).isEqualTo(Duration.ofDays(5));
    }
}
