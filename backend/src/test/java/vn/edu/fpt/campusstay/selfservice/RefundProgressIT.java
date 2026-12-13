package vn.edu.fpt.campusstay.selfservice;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** Slice 14 spec 6.2: the steps of a refund, each with its time, the statement and the missing-account warning. */
class RefundProgressIT extends SelfServiceTestBase {

    static final Instant LEAVE = Instant.parse("2026-12-10T03:00:00Z");
    static final Instant REVIEW = Instant.parse("2026-12-10T05:00:00Z");
    static final Instant ACCEPT = Instant.parse("2026-12-11T03:00:00Z");

    long a;
    long ba;

    @BeforeEach
    void staying() {
        a = student("SE160001", Gender.MALE);
        ba = booking(a, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        heldDeposit(a);
        checkInRecord(ba);
        jdbc.sql("UPDATE inspection_records SET created_at = ?").param(ts(NOW)).update();
    }

    String progress() throws Exception {
        return call(token(a), "GET", "/me/bookings/" + ba + "/refund-progress", null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    static String at(String json, String code) {
        List<String> at = JsonPath.read(json, "$.steps[?(@.code == '" + code + "')].at");
        return at.isEmpty() ? "missing" : at.getFirst();
    }

    @Test
    void stepsFillInAsTheRefundMoves() throws Exception {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.REFUND_PERCENT_VOLUNTARY, "50"); // tỷ lệ là cấu hình (lát 23); test giữ số của 50%
        clock.set(LEAVE);
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, ba, "CHECK_OUT", 2))).andExpect(status().isOk());
        String p = progress();
        assertThat(at(p, "CHECKED_OUT")).isEqualTo(LEAVE.toString());
        assertThat(at(p, "REVIEWED")).isNull();
        assertThat(at(p, "SETTLED")).isNull();
        assertThat((Boolean) JsonPath.read(p, "$.missingAccount")).isFalse(); // lát 23, lỗi 73: no statement yet, nothing to send

        clock.set(REVIEW);
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk()))
                .andExpect(status().isOk());
        p = progress();
        assertThat(at(p, "REVIEWED")).isEqualTo(REVIEW.toString());
        assertThat(at(p, "WAITING")).isEqualTo(REVIEW.toString());
        assertThat((Boolean) JsonPath.read(p, "$.missingAccount")).isTrue(); // the statement shows a room refund
        assertThat(((Number) JsonPath.read(p, "$.statement.roomRefundAmount")).longValue()).isPositive();

        call(token(a), "PUT", "/me/refund-account",
                "{\"bankBin\":\"970436\",\"accountNo\":\"0123456789\",\"holderName\":\"NGUYEN VAN A\"}").andExpect(status().isOk());
        clock.set(ACCEPT);
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk());
        p = progress();
        assertThat(at(p, "SETTLED")).isEqualTo(ACCEPT.toString());
        assertThat(at(p, "REFUNDED")).isNull();
        assertThat((Boolean) JsonPath.read(p, "$.missingAccount")).isFalse();

        List<Long> refunds = jdbc.sql("SELECT id FROM refunds WHERE booking_id = ? ORDER BY id").param(ba).query(Long.class).list();
        assertThat(refunds).hasSize(1); // room fee only, no deposit since lát 23
        clock.set(Instant.parse("2026-12-12T03:00:00Z")); // ngày hoàn không được sau hôm nay (lát 23, lỗi 25)
        call(accountant, "POST", "/admin/refunds/" + refunds.get(0) + "/refund", "{\"refundedOn\":\"2026-12-12\",\"reference\":\"UNC-9\"}")
                .andExpect(status().isOk());
        assertThat(at(progress(), "REFUNDED")).isEqualTo("2026-12-11T17:00:00Z");
    }

    @Test
    void disputedShowsTheDisputeStep() throws Exception {
        clock.set(LEAVE);
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, ba, "CHECK_OUT", 2))).andExpect(status().isOk());
        clock.set(REVIEW);
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk()))
                .andExpect(status().isOk());
        clock.set(ACCEPT);
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/dispute",
                "{\"reason\":\"Tôi không làm hỏng gì trong phòng, xin xem lại\"}").andExpect(status().isCreated());
        String p = progress();
        assertThat(at(p, "DISPUTED")).isEqualTo(ACCEPT.toString());
        assertThat(at(p, "WAITING")).isEqualTo("missing");
    }

    void settleVoluntary() throws Exception {
        clock.set(LEAVE);
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, ba, "CHECK_OUT", 2))).andExpect(status().isOk());
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk()))
                .andExpect(status().isOk());
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk());
    }

    /** Lát 23, lỗi 73: VOLUNTARY refunds 0% by default, so there is nothing to send and no account to ask for. */
    @Test
    void noPendingRefund_doesNotAskForAccount() throws Exception {
        settleVoluntary();
        assertThat(count("SELECT count(*) FROM refunds WHERE student_id = ?", a)).isZero();
        assertThat((Boolean) JsonPath.read(progress(), "$.missingAccount")).isFalse();
    }

    @Test
    void pendingRefund_noAccount_asks() throws Exception {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.REFUND_PERCENT_VOLUNTARY, "50");
        settleVoluntary();
        assertThat((Boolean) JsonPath.read(progress(), "$.missingAccount")).isTrue();
    }

    /** Spec 8.3 A: settle anyway, and tell the student to add the account. */
    @Test
    void settlementWithoutAccountReminds() throws Exception {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.REFUND_PERCENT_VOLUNTARY, "50"); // a room-fee refund to send (no deposit since lát 23)
        clock.set(LEAVE);
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, ba, "CHECK_OUT", 2))).andExpect(status().isOk());
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk()))
                .andExpect(status().isOk());
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE title = 'Đã quyết toán trả phòng'").query(String.class).single())
                .contains("Chưa có số tài khoản");
    }

    /** Lát 23 (V20): a deposit returned before the student had any booking has no booking; it is still theirs to see. */
    @Test
    void refundWithoutBooking_listedForTheStudent() throws Exception {
        jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, NULL, 'DEPOSIT', 500000, 'Hoàn cọc: KTX bỏ thu cọc', now())""").param(a).update();
        call(token(a), "GET", "/me/refunds", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("DEPOSIT"))
                .andExpect(jsonPath("$[0].bookingId").doesNotExist());
        call(accountant, "GET", "/admin/refund-queue", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("DEPOSIT"));
    }

    @Test
    void otherStudentsBookingIsNotFound() throws Exception {
        long b = student("SE160002", Gender.MALE);
        call(token(b), "GET", "/me/bookings/" + ba + "/refund-progress", null).andExpect(status().isNotFound());
    }
}
