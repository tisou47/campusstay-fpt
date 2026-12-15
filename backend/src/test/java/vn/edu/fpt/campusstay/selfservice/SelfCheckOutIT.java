package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 6.2: the student checks out with their record; nothing is settled before the staff review (§11). */
class SelfCheckOutIT extends SelfServiceTestBase {

    static final Instant DEC_11 = Instant.parse("2026-12-11T03:00:00Z");

    @Autowired JobRunner jobs;

    long room;
    long a;
    long booking;

    @BeforeEach
    void checkedIn() {
        room = room(r4, "101", Gender.MALE);
        a = student("SE130001", Gender.MALE);
        booking = booking(a, bed(room, "B1"), fall, "CHECKED_IN");
        heldDeposit(a);
        checkInRecord(booking);
    }

    String record() throws Exception {
        return studentRecord(Map.of(), Map.of(), photos(a, booking, "CHECK_OUT", 2));
    }

    /** Final review #1: leaving before the check-in record was sent must not leave the check-out without a baseline. */
    @Test
    void checkOutBeforeCheckInRecordAutoAccepts() throws Exception {
        long b = student("SE130002", Gender.MALE);
        long early = booking(b, bed(room, "B2"), fall, "CHECKED_IN");
        heldDeposit(b);
        jdbc.sql("UPDATE bookings SET checkin_report_due_at = ? WHERE id = ?")
                .params(Timestamp.from(DEC_11.plus(Duration.ofHours(24))), early).update();
        clock.set(DEC_11);
        call(token(b), "POST", "/me/bookings/" + early + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(b, early, "CHECK_OUT", 2))).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_IN'")
                .param(early).query(String.class).single()).isEqualTo("AUTO");
    }

    /** Lát 26 dòng 75: 500 characters as app 1.2.1 counts them, 520 UTF-16 units. */
    @Test
    void noteOf500CharsWithEmoji_isAccepted() throws Exception {
        clock.set(DEC_11);
        String photo = photos(a, booking, "CHECK_OUT", 1).get(0);
        String note = "a".repeat(480) + "😀".repeat(20);
        String body = studentRecord(Map.of("DESK", "DAMAGED"), Map.of("DESK", photo), photos(a, booking, "CHECK_OUT", 2))
                .replace("Hỏng/mất khi kiểm tra", note);
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out", body).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT items::text FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_OUT'").param(booking)
                .query(String.class).single()).contains(note);
    }

    // R5: TC-174
    @Test
    void checkOut() throws Exception {
        clock.set(DEC_11);
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out", record()).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKOUT_PENDING"))
                .andExpect(jsonPath("$.checkOutDate").value("2026-12-11"));
        assertThat(jdbc.sql("SELECT check_out_date FROM bookings WHERE id = ?").param(booking).query(LocalDate.class).single())
                .isEqualTo("2026-12-11");
        assertThat(jdbc.sql("SELECT due_at FROM staff_tasks WHERE type = 'ROOM_CHECK' AND booking_id = ? AND room_id = ?")
                .params(booking, room).query(Timestamp.class).single().toInstant()).isEqualTo(DEC_11.plus(Duration.ofHours(24)));
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_OUT'")
                .param(booking).query(String.class).single()).isEqualTo("STUDENT");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'SELF_CHECKOUT' AND target_id = ?", String.valueOf(booking)))
                .isEqualTo(1);
        call(token(a), "GET", "/me/door-code", null).andExpect(status().isForbidden());
    }

    @Test
    void rules() throws Exception {
        long other = student("SE130002", Gender.MALE);
        call(token(other), "POST", "/me/bookings/" + booking + "/check-out", record()).andExpect(status().isNotFound());
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, booking, "CHECK_OUT", 1)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_ENOUGH_OVERVIEW_PHOTOS"));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN");
        String body = record();
        jdbc.sql("UPDATE bookings SET status = 'ASSIGNED' WHERE id = ?").param(booking).update();
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out", body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    @Test
    void noSettlementBeforeReview() throws Exception {
        clock.set(DEC_11);
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out", record()).andExpect(status().isOk());
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isConflict());
        clock.set(DEC_11.plus(Duration.ofHours(100)));
        jobs.tick(clock.instant(), true);
        assertThat(bookingStatus(booking)).isEqualTo("CHECKOUT_PENDING");
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isZero();
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(a).query(String.class).single())
                .isEqualTo("HELD");
    }
}
