package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lát 23, lỗi 25 (ngày hoàn không sau hôm nay) và 63 (hoàn lần hai giữ mã tham chiếu cũ). Hôm nay là 09/12/2026. */
class RefundFixesIT extends OperationsTestBase {

    private long refund() {
        long s = student("SE180001", Gender.MALE);
        long b = booking(s, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_OUT");
        return jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, 'ROOM_FEE', 500000, 'Hoàn tiền phòng', now()) RETURNING id""")
                .params(s, b).query(Long.class).single();
    }

    private long transaction(long refundDue) {
        return jdbc.sql("""
                        INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, result, refund_due, created_at)
                        VALUES ('TEST', 'tx1', 300000, 'CS99999999', now(), 'UNMATCHED', ?, now()) RETURNING id""")
                .param(refundDue).query(Long.class).single();
    }

    private static String body(String day, String reference) {
        return "{\"refundedOn\":\"" + day + "\",\"reference\":\"" + reference + "\"}";
    }

    // R5: TC-109
    @Test
    void refund_futureDate_422() throws Exception {
        long id = refund();
        call(accountant, "POST", "/admin/refunds/" + id + "/refund", body("2026-12-10", "FT1"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("REFUND_DATE_IN_FUTURE"));
        assertThat(count("SELECT count(*) FROM refunds WHERE refunded_at IS NOT NULL")).isZero();
    }

    // R5: TC-108
    @Test
    void refund_today_ok() throws Exception {
        long id = refund();
        call(accountant, "POST", "/admin/refunds/" + id + "/refund", body("2026-12-09", "FT1"))
                .andExpect(status().isOk());
    }

    @Test
    void transaction_futureDate_422() throws Exception {
        long id = transaction(100_000);
        call(accountant, "POST", "/admin/payments/transactions/" + id + "/refund", body("2026-12-10", "FT1"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("REFUND_DATE_IN_FUTURE"));
        assertThat(count("SELECT count(*) FROM payment_transactions WHERE refunded_at IS NOT NULL")).isZero();
    }

    /** Lát 27, dòng 64: hàng chờ thêm số phải hoàn gốc và số đã hoàn; {@code amount} vẫn là phần còn lại. */
    @Test
    void queue_partlyRefundedTransaction_showsDueAndRefunded() throws Exception {
        long id = transaction(100_000);
        call(accountant, "POST", "/admin/payments/transactions/" + id + "/refund", body("2026-12-01", "REF1"))
                .andExpect(status().isOk());
        jdbc.sql("UPDATE payment_transactions SET refund_due = refund_due + 50000 WHERE id = ?").param(id).update();
        call(accountant, "GET", "/admin/refund-queue", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].amount").value(50000))
                .andExpect(jsonPath("$[0].refundDue").value(150000))
                .andExpect(jsonPath("$[0].refundedAmount").value(100000));
    }

    @Test
    void queue_refundRow_dueIsAmount() throws Exception {
        refund();
        call(accountant, "GET", "/admin/refund-queue", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].amount").value(500000))
                .andExpect(jsonPath("$[0].refundDue").value(500000))
                .andExpect(jsonPath("$[0].refundedAmount").value(0));
    }

    @Test
    void transaction_secondRefund_keepsFirstReference() throws Exception {
        long id = transaction(100_000);
        call(accountant, "POST", "/admin/payments/transactions/" + id + "/refund", body("2026-12-01", "REF1"))
                .andExpect(status().isOk());
        jdbc.sql("UPDATE payment_transactions SET refund_due = refund_due + 50000 WHERE id = ?").param(id).update();
        call(accountant, "POST", "/admin/payments/transactions/" + id + "/refund", body("2026-12-08", "REF2"))
                .andExpect(status().isOk());

        Map<String, Object> row = jdbc.sql("""
                SELECT refund_note, refunded_amount, refunded_at FROM payment_transactions WHERE id = ?""")
                .param(id).query().singleRow();
        assertThat((String) row.get("refund_note")).contains("REF1", "REF2", "08/12/2026", "50.000");
        assertThat(money(row.get("refunded_amount"))).isEqualByComparingTo("150000");
        assertThat(((java.sql.Timestamp) row.get("refunded_at")).toInstant())
                .isEqualTo(java.time.LocalDate.of(2026, 12, 8).atStartOfDay(vn.edu.fpt.campusstay.common.ClockConfig.ZONE).toInstant());
    }
}
