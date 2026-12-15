package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec §9 and test 11: "Cần hoàn" shows transaction refunds and the refunds table; "Đã hoàn" clears one. */
class RefundIT extends OperationsTestBase {

    // R5: TC-106
    @Test
    void queueMergesBothSources_andMarkingRemovesIt() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long b = booking(s, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_OUT");
        jdbc.sql("""
                INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, result, refund_due, created_at)
                VALUES ('TEST', 'tx1', 200000, 'CS99999999', now(), 'UNMATCHED', 200000, now())""").update();
        long refundId = jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, 'DEPOSIT', 500000, 'Hoàn cọc', now()) RETURNING id""")
                .params(s, b).query(Long.class).single();

        call(accountant, "GET", "/admin/refund-queue", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].source", containsInAnyOrder("TRANSACTION", "REFUND")))
                .andExpect(jsonPath("$[?(@.source == 'REFUND')].studentCode").value("SE180001"))
                .andExpect(jsonPath("$[?(@.source == 'REFUND')].kind").value("DEPOSIT"))
                .andExpect(jsonPath("$[?(@.source == 'REFUND')].amount").value(500000));

        String body = "{\"refundedOn\":\"2026-12-09\",\"reference\":\"FT123\",\"note\":\"đã chuyển\"}";
        call(staff, "POST", "/admin/refunds/" + refundId + "/refund", body).andExpect(status().isForbidden());
        call(accountant, "POST", "/admin/refunds/" + refundId + "/refund", body).andExpect(status().isOk())
                .andExpect(jsonPath("$.refundRef").value("FT123"));
        call(accountant, "POST", "/admin/refunds/" + refundId + "/refund", body)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOTHING_TO_REFUND"));
        call(manager, "POST", "/admin/refunds/999999/refund", body).andExpect(status().isNotFound());
        call(accountant, "POST", "/admin/refunds/" + refundId + "/refund", "{\"refundedOn\":\"2026-12-09\"}")
                .andExpect(status().isBadRequest());

        // told once, with the amount and the day but never the bank reference
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ?").param(s).query(String.class).single())
                .contains("500.000 ₫", "09/12/2026").doesNotContain("FT123");

        call(accountant, "GET", "/admin/refund-queue", null).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].source").value("TRANSACTION"));
        assertThat(count("SELECT count(*) FROM refunds WHERE refunded_at IS NOT NULL")).isEqualTo(1);
    }
}
