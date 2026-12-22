package vn.edu.fpt.campusstay.termination;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Past the last day (spec 2026-12-22 cham-dut-giua-ky §4.2 rule 7), and what the student sees. */
class TerminationOverdueIT extends OperationsTestBase {
    private static final String ME = "/me/stays";

    @Autowired JobRunner jobs;

    private long student;
    private long room;
    private long stay;

    @BeforeEach
    void living() {
        room = room(r4, "101", Gender.MALE);
        student = student("SE180001", Gender.MALE);
        stay = booking(student, bed(room, "B1"), fall, "CHECKED_IN");
        jobs.tick(clock.instant(), true);
    }

    private long decide(String leaveBy) throws Exception {
        return id(call(manager, "POST", "/admin/terminations", TerminationIT.body(stay, "DISCIPLINE", "Lý do đủ dài rồi", leaveBy))
                .andExpect(status().isCreated()));
    }

    private void day(String isoDate) {
        clock.set(Instant.parse(isoDate + "T03:00:00Z"));
        jobs.tick(clock.instant(), true);
    }

    private long reminders() {
        return count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Bạn đã quá hạn rời ký túc xá'", student);
    }

    private List<Integer> forced() throws Exception {
        List<Integer> ids = read(call(staff, "GET", "/admin/forced-checkouts", null).andExpect(status().isOk()), "$[*].id");
        List<Integer> todo = read(call(staff, "GET", "/dashboard/todo", null).andExpect(status().isOk()),
                "$[?(@.key == 'FORCED_CHECKOUT')].count");
        assertThat(todo.isEmpty() ? 0 : todo.getFirst()).isEqualTo(ids.size());
        return ids;
    }

    @Test
    void leavingOnTheLastDayIsNotOverdue() throws Exception {
        decide("2026-12-31");
        day("2026-12-31");
        assertThat(reminders()).isZero();
        assertThat(forced()).isEmpty();
        call(token(student), "GET", ME, null).andExpect(jsonPath("$[0].termination.overdue").value(false));
        checkOutAndSettle(stay, "{\"items\":%s,\"photoIds\":[]}".formatted(allOk())).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomRefundAmount").value(0));
    }

    @Test
    void remindsOncePerDayUntilTheyLeave() throws Exception {
        decide("2026-12-15");
        day("2026-12-15");
        assertThat(reminders()).isZero();
        day("2026-12-16");
        day("2026-12-16");
        assertThat(reminders()).isEqualTo(1);
        day("2026-12-19"); // the server was off for two days: one reminder, not three
        assertThat(reminders()).isEqualTo(2);
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_PENDING' WHERE id = ?").param(stay).update();
        day("2026-12-20");
        assertThat(reminders()).isEqualTo(2);
    }

    /** Spec §2: a decision is told in the app only, never by email. */
    @Test
    void neverEmails() throws Exception {
        long id = decide("2026-12-15");
        day("2026-12-16");
        assertThat(reminders()).isEqualTo(1);
        call(manager, "POST", "/admin/terminations/" + id + "/cancel", "{\"reason\":\"Đã xem xét lại hồ sơ\"}").andExpect(status().isOk());
        verify(mailSender, after(500).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void overstayTakesOver() throws Exception {
        decide("2026-12-15");
        jdbc.sql("UPDATE bookings SET status = 'OVERSTAY' WHERE id = ?").param(stay).update();
        day("2027-01-03");
        assertThat(reminders()).isZero();
        assertThat(forced()).containsExactly((int) stay);
    }

    @Test
    void forcedListHasEachStayOnce() throws Exception {
        long id = decide("2026-12-15");
        assertThat(forced()).isEmpty();
        day("2026-12-16");
        assertThat(forced()).containsExactly((int) stay);
        jdbc.sql("UPDATE students SET academic_status = 'DROPPED' WHERE id = ?").param(student).update();
        assertThat(forced()).containsExactly((int) stay);
        jdbc.sql("UPDATE students SET academic_status = 'ACTIVE' WHERE id = ?").param(student).update();
        call(manager, "POST", "/admin/terminations/" + id + "/cancel", "{\"reason\":\"Đã xem xét lại hồ sơ\"}").andExpect(status().isOk());
        assertThat(forced()).isEmpty();
    }

    @Test
    void studentSeesTheDecision() throws Exception {
        call(token(student), "GET", ME, null).andExpect(jsonPath("$[0].termination").isEmpty());
        long id = decide("2026-12-15");
        call(token(student), "GET", ME, null).andExpect(jsonPath("$[0].termination.reason").value("DISCIPLINE"))
                .andExpect(jsonPath("$[0].termination.note").value("Lý do đủ dài rồi"))
                .andExpect(jsonPath("$[0].termination.leaveBy").value("2026-12-15"))
                .andExpect(jsonPath("$[0].termination.overdue").value(false));
        day("2026-12-16");
        call(token(student), "GET", ME, null).andExpect(jsonPath("$[0].termination.overdue").value(true));
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(stay).update();
        call(token(student), "GET", ME, null).andExpect(jsonPath("$[0].termination").isEmpty());
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN' WHERE id = ?").param(stay).update();
        call(manager, "POST", "/admin/terminations/" + id + "/cancel", "{\"reason\":\"Đã xem xét lại hồ sơ\"}").andExpect(status().isOk());
        call(token(student), "GET", ME, null).andExpect(jsonPath("$[0].termination").isEmpty());
    }
}
