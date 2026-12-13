package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 14 spec 3.5: the manager changes how a pending charge is split; the statement goes out again with a new 72 hours. */
class DamageSplitEditIT extends DamageTestBase {

    static final Instant EDIT = DEC_11.plus(Duration.ofHours(5));

    long charge;

    void setUpCharge() throws Exception {
        aLeavesWithBrokenAirCon();
        charge = jdbc.sql("SELECT id FROM damage_charges").query(Long.class).single();
        clock.set(EDIT);
    }

    String split(long sa, long sb, long sc, String reason) {
        return "{\"shares\":[{\"bookingId\":%d,\"amount\":%d},{\"bookingId\":%d,\"amount\":%d},{\"bookingId\":%d,\"amount\":%d}],\"reason\":%s}"
                .formatted(ba, sa, bb, sb, bc, sc, reason == null ? "null" : "\"" + reason + "\"");
    }

    String path() {
        return "/admin/bookings/" + ba + "/damage-charges/" + charge + "/shares";
    }

    @Test
    void managerMovesAllToOne() throws Exception {
        setUpCharge();
        call(manager, "PUT", path(), split(8_000_000, 0, 0, "A làm hỏng một mình")).andExpect(status().isOk())
                .andExpect(jsonPath("$.shares[0].amount").value(8000000)).andExpect(jsonPath("$.shares[0].leaver").value(true))
                .andExpect(jsonPath("$.shares[1].amount").value(0));
        call(staff, "GET", "/admin/bookings/" + ba + "/checkout-review", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.damageAmount").value(8000000))
                .andExpect(jsonPath("$.review.statement.damageInvoiceAmount").value(7500000));
        assertThat(jdbc.sql("SELECT review_due_at FROM bookings WHERE id = ?").param(ba).query(Timestamp.class).single()
                .toInstant()).isEqualTo(EDIT.plus(Duration.ofHours(72)));
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Cách chia bồi thường đã thay đổi'", b))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Cách chia bồi thường đã thay đổi'", c))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Bảng kê trả phòng đã cập nhật'", a))
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'DAMAGE_SPLIT_EDIT'").query(String.class).single())
                .isEqualTo("A làm hỏng một mình");
        call(staff, "GET", "/admin/bookings/" + ba + "/damage-charges", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].itemName").value("Điều hòa")).andExpect(jsonPath("$[0].shares.length()").value(3));
    }

    @Test
    void managerDropsOne() throws Exception {
        setUpCharge();
        call(manager, "PUT", path(), split(4_000_000, 4_000_000, 0, "C vào sau khi hỏng")).andExpect(status().isOk());
        assertThat(shares("AIR_CON")).containsExactly(ba + ":4000000", bb + ":4000000", bc + ":0");
        call(staff, "GET", "/admin/bookings/" + ba + "/checkout-review", null)
                .andExpect(jsonPath("$.review.statement.damageAmount").value(4000000));
    }

    @Test
    void reduceTotalIsPartialWaiver() throws Exception {
        setUpCharge();
        call(manager, "PUT", path(), split(2_000_000, 2_000_000, 2_000_000, "Miễn một phần")).andExpect(status().isOk());
    }

    @Test
    void handSetDamageClearedByEdit() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, java.util.Map.of("AIR_CON", "DAMAGED"));
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"damageAmount\":100000,\"damageReason\":\"Giảm\"}"
                        .formatted(items(java.util.Map.of("AIR_CON", "DAMAGED")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.damageAmount").value(100000));
        charge = jdbc.sql("SELECT id FROM damage_charges").query(Long.class).single();
        call(manager, "PUT", path(), split(3_000_000, 2_500_000, 2_500_000, "Chia lại")).andExpect(status().isOk());
        call(staff, "GET", "/admin/bookings/" + ba + "/checkout-review", null)
                .andExpect(jsonPath("$.review.statement.damageAmount").value(3000000))
                .andExpect(jsonPath("$.review.damageAmount").doesNotExist());
    }

    @Test
    void editOfRoommatesOnlyKeepsHandSetDamage() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, java.util.Map.of("AIR_CON", "DAMAGED"));
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"damageAmount\":100000,\"damageReason\":\"Giảm\"}"
                        .formatted(items(java.util.Map.of("AIR_CON", "DAMAGED")))).andExpect(status().isOk());
        charge = jdbc.sql("SELECT id FROM damage_charges").query(Long.class).single();
        call(manager, "PUT", path(), split(2_667_000, 5_333_000, 0, "C không dùng điều hòa")).andExpect(status().isOk());
        call(staff, "GET", "/admin/bookings/" + ba + "/checkout-review", null)
                .andExpect(jsonPath("$.review.statement.damageAmount").value(100000))
                .andExpect(jsonPath("$.review.damageAmount").value(100000));
    }

    @Test
    void exceedTotalRejected() throws Exception {
        setUpCharge();
        call(manager, "PUT", path(), split(4_000_000, 4_000_000, 1_000, "Quá tổng")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SHARES_EXCEED_TOTAL"));
    }

    @Test
    void strangerBookingRejected() throws Exception {
        setUpCharge();
        String body = "{\"shares\":[{\"bookingId\":%d,\"amount\":1000}],\"reason\":\"Người lạ\"}".formatted(bc + 100);
        call(manager, "PUT", path(), body).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void staffForbidden() throws Exception {
        setUpCharge();
        call(staff, "PUT", path(), split(8_000_000, 0, 0, "Nhân viên")).andExpect(status().isForbidden());
    }

    @Test
    void notInReviewRejected() throws Exception {
        setUpCharge();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk());
        call(manager, "PUT", path(), split(8_000_000, 0, 0, "Muộn")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    @Test
    void blankReasonRejected() throws Exception {
        setUpCharge();
        call(manager, "PUT", path(), split(8_000_000, 0, 0, " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertThat(shares("AIR_CON")).containsExactly(ba + ":2667000", bb + ":2667000", bc + ":2666000");
    }

    /** Lát 23, lỗi 58: sinh viên đồng ý theo bảng kê đã xem; quản lý sửa cách chia sau đó thì 409. */
    @Test
    void accept_afterResend_withOldReviewedAt_409() throws Exception {
        setUpCharge();
        String seen = read(call(token(a), "GET", "/me/bookings/" + ba + "/settlement", null)
                .andExpect(status().isOk()), "$.reviewedAt");
        call(manager, "PUT", path(), split(8_000_000, 0, 0, "A làm hỏng một mình")).andExpect(status().isOk());
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", "{\"reviewedAt\":\"" + seen + "\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STATEMENT_CHANGED"));
        assertThat(bookingStatus(ba)).isEqualTo("CHECKOUT_REVIEW");
        String fresh = read(call(token(a), "GET", "/me/bookings/" + ba + "/settlement", null), "$.reviewedAt");
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", "{\"reviewedAt\":\"" + fresh + "\"}")
                .andExpect(status().isOk());
    }

    /** Lát 23, lỗi 70: một người xuất hiện hai lần thì 422, phần chia không đổi. */
    @Test
    void editSplit_sameBookingTwice_422() throws Exception {
        setUpCharge();
        List<String> before = shares("AIR_CON");
        call(manager, "PUT", path(), "{\"shares\":[{\"bookingId\":%d,\"amount\":100000},{\"bookingId\":%d,\"amount\":50000}],\"reason\":\"Trùng\"}"
                .formatted(ba, ba)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SHARE"));
        assertThat(shares("AIR_CON")).isEqualTo(before);
    }

    /** BA 14/12/2026: gửi lại bảng kê ghi resent_at, giữ reviewed_at là giờ nhân viên quầy kiểm phòng. */
    @Test
    void resend_keepsReviewedAt_versionMovesToResentAt() throws Exception {
        setUpCharge();
        java.sql.Timestamp reviewed = jdbc.sql("SELECT reviewed_at FROM checkout_reviews WHERE booking_id = ?").param(ba)
                .query(java.sql.Timestamp.class).single();
        call(manager, "PUT", path(), split(8_000_000, 0, 0, "A làm hỏng một mình")).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT reviewed_at FROM checkout_reviews WHERE booking_id = ?").param(ba)
                .query(java.sql.Timestamp.class).single()).isEqualTo(reviewed);
        call(staff, "GET", "/admin/bookings/" + ba + "/checkout-review", null)
                .andExpect(jsonPath("$.review.reviewedAt").value(reviewed.toInstant().toString()));
        call(token(a), "GET", "/me/bookings/" + ba + "/settlement", null)
                .andExpect(jsonPath("$.reviewedAt").value(EDIT.toString()));
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", "{\"reviewedAt\":\"" + EDIT + "\"}")
                .andExpect(status().isOk());
    }
}
