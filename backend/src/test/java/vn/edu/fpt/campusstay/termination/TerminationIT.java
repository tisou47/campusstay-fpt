package vn.edu.fpt.campusstay.termination;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Buộc rời (spec 2026-12-22 cham-dut-giua-ky §4.2): deciding, listing, cancelling. */
class TerminationIT extends OperationsTestBase {
    private static final String ADMIN = "/admin/terminations";

    private long student;
    private long room;
    private long stay;

    @BeforeEach
    void stay() {
        room = room(r4, "101", Gender.MALE);
        student = student("SE180001", Gender.MALE);
        stay = booking(student, bed(room, "B1"), fall, "CHECKED_IN");
    }

    static String body(long booking, String reason, String note, String leaveBy) {
        return "{\"bookingId\":%d,\"reason\":\"%s\",\"note\":\"%s\",\"leaveBy\":\"%s\"}".formatted(booking, reason, note, leaveBy);
    }

    private ResultActions decide(long booking, String leaveBy) throws Exception {
        return call(manager, "POST", ADMIN, body(booking, "DISCIPLINE", "Vi phạm nội quy nhiều lần", leaveBy));
    }

    private ResultActions cancel(long id) throws Exception {
        return call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\" Đã xem xét lại hồ sơ \"}");
    }

    private void stayBecomes(String status) {
        jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(status, stay).update();
    }

    private String only(String status) throws Exception {
        List<String> all = read(call(manager, "GET", ADMIN, null).andExpect(status().isOk()), "$.items[*].status");
        assertThat(all).hasSize(1);
        for (String s : List.of("OPEN", "OVERDUE", "LEAVING", "LEFT", "CANCELLED")) {
            call(manager, "GET", ADMIN + "?status=" + s, null).andExpect(jsonPath("$.items.length()").value(s.equals(status) ? 1 : 0))
                    .andExpect(jsonPath("$.total").value(s.equals(status) ? 1 : 0));
        }
        return all.getFirst();
    }

    @Test
    void managerDecides() throws Exception {
        call(manager, "POST", ADMIN, body(stay, "DISCIPLINE", "  Vi phạm nội quy nhiều lần ", "2026-12-15"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId").value(stay))
                .andExpect(jsonPath("$.studentCode").value("SE180001"))
                .andExpect(jsonPath("$.room").value("DOM_A-101"))
                .andExpect(jsonPath("$.bedLabel").value("B1"))
                .andExpect(jsonPath("$.reason").value("DISCIPLINE"))
                .andExpect(jsonPath("$.note").value("Vi phạm nội quy nhiều lần"))
                .andExpect(jsonPath("$.leaveBy").value("2026-12-15"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.createdBy").isNotEmpty())
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()));
        assertThat(bookingStatus(stay)).isEqualTo("CHECKED_IN");
        String told = jdbc.sql("SELECT body FROM notifications WHERE student_id = ? AND title = 'Quyết định rời ký túc xá'")
                .param(student).query(String.class).single();
        assertThat(told).contains("15/12/2026", "kỷ luật", "Vi phạm nội quy nhiều lần");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'TERMINATION_CREATE'")).isEqualTo(1);
    }

    @Test
    void rejectsBadInput() throws Exception {
        call(manager, "POST", ADMIN, body(stay, "VOLUNTARY", "Lý do đủ dài rồi", "2026-12-15")).andExpect(status().isBadRequest());
        for (String note : List.of("123456789", "   123456789   ", "x".repeat(501))) {
            call(manager, "POST", ADMIN, body(stay, "SCHOOL", note, "2026-12-15")).andExpect(status().isBadRequest());
        }
        for (String day : List.of("2026-12-08", "2027-01-01")) {
            decide(stay, day).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("LEAVE_BY_INVALID"));
        }
        assertThat(count("SELECT count(*) FROM terminations")).isZero();
        long first = id(decide(stay, "2026-12-09").andExpect(status().isCreated()));
        cancel(first).andExpect(status().isOk());
        decide(stay, "2026-12-31").andExpect(status().isCreated());
    }

    @Test
    void onlyACheckedInStay() throws Exception {
        for (String s : List.of("ASSIGNED", "OVERSTAY", "CHECKOUT_PENDING", "CHECKED_OUT")) {
            stayBecomes(s);
            decide(stay, "2026-12-15").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        }
        decide(999_999, "2026-12-15").andExpect(status().isNotFound());
    }

    @Test
    void oneOpenDecisionPerStay() throws Exception {
        long first = id(decide(stay, "2026-12-15").andExpect(status().isCreated()));
        decide(stay, "2026-12-16").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_TERMINATED"));
        cancel(first).andExpect(status().isOk());
        decide(stay, "2026-12-16").andExpect(status().isCreated());
    }

    @Test
    void statusFollowsTheStay() throws Exception {
        decide(stay, "2026-12-15").andExpect(status().isCreated());
        assertThat(only("OPEN")).isEqualTo("OPEN");
        clock.set(Instant.parse("2026-12-15T16:59:00Z"));
        assertThat(only("OPEN")).isEqualTo("OPEN");
        clock.set(Instant.parse("2026-12-15T17:00:00Z"));
        assertThat(only("OVERDUE")).isEqualTo("OVERDUE");
        stayBecomes("OVERSTAY");
        assertThat(only("OVERDUE")).isEqualTo("OVERDUE");
        stayBecomes("CHECKOUT_PENDING");
        assertThat(only("LEAVING")).isEqualTo("LEAVING");
        stayBecomes("CHECKOUT_REVIEW");
        assertThat(only("LEAVING")).isEqualTo("LEAVING");
        stayBecomes("CHECKED_OUT");
        assertThat(only("LEFT")).isEqualTo("LEFT");
    }

    @Test
    void overdueFirstThenTheNearestDay() throws Exception {
        long b = booking(student("SE180002", Gender.MALE), bed(room, "B2"), fall, "CHECKED_IN");
        long c = booking(student("SE180003", Gender.MALE), bed(room, "B3"), fall, "CHECKED_IN");
        decide(stay, "2026-12-20");
        decide(b, "2026-12-10");
        decide(c, "2026-12-12");
        clock.set(Instant.parse("2026-12-11T03:00:00Z"));
        List<String> codes = read(call(staff, "GET", ADMIN, null).andExpect(status().isOk()), "$.items[*].studentCode");
        assertThat(codes).containsExactly("SE180002", "SE180003", "SE180001");
    }

    @Test
    void cancelOnlyBeforeCheckOut() throws Exception {
        long id = id(decide(stay, "2026-12-15"));
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"ngắn\"}").andExpect(status().isBadRequest());
        stayBecomes("CHECKOUT_PENDING");
        cancel(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERMINATION_CLOSED"));
        stayBecomes("OVERSTAY");
        cancel(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelReason").value("Đã xem xét lại hồ sơ"))
                .andExpect(jsonPath("$.cancelledBy").isNotEmpty());
        assertThat(only("CANCELLED")).isEqualTo("CANCELLED");
        cancel(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERMINATION_CLOSED"));
        cancel(999_999).andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM notifications WHERE title = 'Quyết định rời ký túc xá đã được hủy'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'TERMINATION_CANCEL'")).isEqualTo(1);
    }

    @Test
    void roles() throws Exception {
        long id = id(decide(stay, "2026-12-15").andExpect(status().isCreated()));
        call(staff, "GET", ADMIN, null).andExpect(status().isOk());
        for (String t : List.of(staff, accountant, token(student))) {
            call(t, "POST", ADMIN, body(stay, "SCHOOL", "Lý do đủ dài rồi", "2026-12-15")).andExpect(status().isForbidden());
            call(t, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Lý do đủ dài rồi\"}").andExpect(status().isForbidden());
        }
        call(accountant, "GET", ADMIN, null).andExpect(status().isForbidden());
        call(token(student), "GET", ADMIN, null).andExpect(status().isForbidden());
    }
}
