package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lát 23, BR-HOAN-03..07: tiền phòng hoàn theo lý do rời. Kỳ 10/10/2026–07/02/2027 (120 ngày), giá 4.200.000;
 * hôm nay 09/12/2026 còn 60 ngày, nên hoàn 100% là 2.100.000.
 */
class LeaveReasonIT extends OperationsTestBase {

    long term;
    long student;
    long booking;

    @BeforeEach
    void checkedIn() {
        term = term("SUMMER", 2026, "ACTIVE", "2026-10-10", "2027-02-07");
        price(term, r2, 4_200_000);
        student = student("SE180001", Gender.MALE);
        booking = booking(student, bed(room(r2, "201", Gender.MALE), "B1"), term, "CHECKED_IN");
    }

    String body(String reason) {
        return "{\"items\":%s,\"photoIds\":[]%s}".formatted(allOk(),
                reason == null ? "" : ",\"leaveReason\":\"" + reason + "\"");
    }

    ResultActions leave(String token, String reason) throws Exception {
        return checkOutAndSettle(token, booking, body(reason));
    }

    long roomRefund() {
        return count("SELECT coalesce(sum(amount), 0) FROM refunds WHERE kind = 'ROOM_FEE' AND student_id = ?", student);
    }

    @Test
    void voluntary_refundsZero() throws Exception {
        leave(staff, "VOLUNTARY").andExpect(status().isOk()).andExpect(jsonPath("$.roomRefundAmount").value(0));
        assertThat(count("SELECT count(*) FROM refunds WHERE kind = 'ROOM_FEE'")).isZero();
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_OUT");
    }

    // R5: TC-082
    @Test
    void school_byManager_refundsFullUnusedDays() throws Exception {
        leave(manager, "SCHOOL").andExpect(status().isOk()).andExpect(jsonPath("$.roomRefundAmount").value(2_100_000));
        assertThat(roomRefund()).isEqualTo(2_100_000);
    }

    @Test
    void discipline_refundsZero() throws Exception {
        leave(staff, "DISCIPLINE").andExpect(status().isOk()).andExpect(jsonPath("$.roomRefundAmount").value(0));
        assertThat(roomRefund()).isZero();
    }

    // R5: TC-084
    @Test
    void school_byClerk_403() throws Exception {
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out/preview", body("SCHOOL"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("LEAVE_REASON_FORBIDDEN"));
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", body("SCHOOL"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("LEAVE_REASON_FORBIDDEN"));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN");
        // the review of a student's own check-out too
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_PENDING', check_out_date = '2026-12-09' WHERE id = ?")
                .param(booking).update();
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review/preview", body("SCHOOL"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("LEAVE_REASON_FORBIDDEN"));
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review", body("SCHOOL"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("LEAVE_REASON_FORBIDDEN"));
        call(manager, "POST", "/admin/bookings/" + booking + "/checkout-review/preview", body("SCHOOL"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roomRefundAmount").value(2_100_000));
    }

    @Test
    void earlyLeave_withoutReason_422() throws Exception {
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out/preview", body(null))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("LEAVE_REASON_REQUIRED"));
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", body(null))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("LEAVE_REASON_REQUIRED"));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN");
    }

    @Test
    void leaveAtTermEnd_reasonIgnored() throws Exception {
        clock.set(Instant.parse("2027-02-07T03:00:00Z"));
        leave(staff, null).andExpect(status().isOk()).andExpect(jsonPath("$.roomRefundAmount").value(0))
                .andExpect(jsonPath("$.leaveReason").doesNotExist());
    }

    @Test
    void percentFromSettings() throws Exception {
        setting(SettingKey.REFUND_PERCENT_SCHOOL, "50");
        leave(manager, "SCHOOL").andExpect(status().isOk()).andExpect(jsonPath("$.roomRefundAmount").value(1_050_000));
    }

    @Test
    void forcedLeave_usesVoluntary() throws Exception {
        long dropped = student("SE180002", Gender.MALE, "DROPPED");
        long assigned = booking(dropped, bed(room(r2, "202", Gender.MALE), "B1"), term, "ASSIGNED");
        call(staff, "POST", "/admin/bookings/" + assigned + "/check-out", body(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomRefundAmount").value(0));
        assertThat(bookingStatus(assigned)).isEqualTo("CANCELLED");
        assertThat(count("SELECT count(*) FROM refunds WHERE kind = 'ROOM_FEE'")).isZero();
    }

    @Test
    void reasonIsAudited_andOnStatement() throws Exception {
        call(manager, "POST", "/admin/bookings/" + booking + "/check-out", body("SCHOOL")).andExpect(status().isOk());
        String after = jdbc.sql("SELECT after_state::text FROM audit_log WHERE action = 'STAFF_CHECKOUT'").query(String.class).single();
        assertThat(after).contains("\"leaveReason\": \"SCHOOL\"", "\"leavePercent\": 100");
        call(token(student), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.statement.leaveReason").value("SCHOOL"));
        call(token(student), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT leave_reason FROM checkout_settlements WHERE booking_id = ?").param(booking)
                .query(String.class).single()).isEqualTo("SCHOOL");
    }

    @Test
    void statementSentBeforeDeploy_settlesAsVoluntary() throws Exception {
        call(manager, "POST", "/admin/bookings/" + booking + "/check-out", body("SCHOOL")).andExpect(status().isOk());
        jdbc.sql("UPDATE checkout_reviews SET leave_reason = NULL WHERE booking_id = ?").param(booking).update();
        call(token(student), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomRefundAmount").value(0)).andExpect(jsonPath("$.leaveReason").value("VOLUNTARY"));
        assertThat(roomRefund()).isZero();
    }
}
