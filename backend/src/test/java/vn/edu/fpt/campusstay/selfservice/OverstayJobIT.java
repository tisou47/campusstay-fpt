package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 14 spec 5.1–5.2: a stay past the term end plus OVERSTAY_GRACE_HOURS becomes OVERSTAY. */
class OverstayJobIT extends SelfServiceTestBase {

    /** FALL ends 31/12/2026; with 24 grace hours the grace ends 00:00 02/01/2027 in Vietnam = 01/01 17:00Z. */
    static final Instant GRACE_END = Instant.parse("2027-01-01T17:00:00Z");

    @Autowired JobRunner jobs;

    long room;
    long a;
    long ba;

    @BeforeEach
    void staying() {
        room = room(r4, "101", Gender.MALE);
        a = student("SE150001", Gender.MALE);
        ba = booking(a, bed(room, "B1"), fall, "CHECKED_IN");
    }

    void tickAt(Instant at) {
        clock.set(at);
        jobs.tick(at, true);
    }

    long reminders() {
        return count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Bạn đang ở quá hạn trả phòng'", a);
    }

    // R5: TC-172
    @Test
    void marksAtGraceEnd() {
        tickAt(GRACE_END.minusSeconds(1));
        assertThat(bookingStatus(ba)).isEqualTo("CHECKED_IN");
        tickAt(GRACE_END);
        assertThat(bookingStatus(ba)).isEqualTo("OVERSTAY");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'OVERSTAY_MARK' AND target_id = ?", String.valueOf(ba))).isEqualTo(1);
    }

    @Test
    void graceHoursSetting() {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.OVERSTAY_GRACE_HOURS, "36");
        tickAt(GRACE_END.plusSeconds(12 * 3600 - 1));
        assertThat(bookingStatus(ba)).isEqualTo("CHECKED_IN");
        tickAt(GRACE_END.plusSeconds(12 * 3600));
        assertThat(bookingStatus(ba)).isEqualTo("OVERSTAY");
    }

    @Test
    void sameBedRolloverSkipped() {
        long next = booking(a, bed(room, "B1"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(ba, next).update();
        tickAt(GRACE_END.plusSeconds(3600));
        assertThat(bookingStatus(ba)).isEqualTo("CHECKED_IN");
    }

    /** Spec 5.1: a same-bed renewal never overstays, so leaving during the break costs no overstay either. */
    @Test
    void sameBedRenewalLeavingInTheBreakPaysNoOverstay() throws Exception {
        long next = booking(a, bed(room, "B1"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(ba, next).update();
        heldDeposit(a);
        checkInRecord(ba);
        jdbc.sql("UPDATE inspection_records SET created_at = ?").param(ts(NOW)).update();
        tickAt(Instant.parse("2027-01-03T03:00:00Z")); // SPRING (same bed) starts 04/01
        assertThat(bookingStatus(ba)).isEqualTo("CHECKED_IN");
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(java.util.Map.of(), java.util.Map.of(), photos(a, ba, "CHECK_OUT", 2))).andExpect(status().isOk());
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.overstayDays").value(0))
                .andExpect(jsonPath("$.review.statement.overstayAmount").value(0));
    }

    @Test
    void otherBedNextTermStillMarked() {
        long next = booking(a, bed(room, "B2"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(ba, next).update();
        tickAt(GRACE_END);
        assertThat(bookingStatus(ba)).isEqualTo("OVERSTAY");
    }

    @Test
    void remindsOncePerDayOneOpenTask() {
        tickAt(GRACE_END);
        tickAt(GRACE_END.plusSeconds(6 * 3600));
        assertThat(reminders()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'OVERSTAY_CONTACT' AND booking_id = ? AND status = 'OPEN'", ba))
                .isEqualTo(1);
        tickAt(GRACE_END.plusSeconds(24 * 3600));
        assertThat(reminders()).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'OVERSTAY_CONTACT' AND booking_id = ?", ba)).isEqualTo(1);
    }

    @Test
    void overstayCannotSeeDoorCode() throws Exception {
        tickAt(GRACE_END);
        call(token(a), "GET", "/me/door-code", null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DOOR_CODE_HIDDEN"));
    }
}
