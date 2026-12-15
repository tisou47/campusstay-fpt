package vn.edu.fpt.campusstay.payment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lát 23 (BR-BT-06): the accountant writes off a debt nobody will pay; no new invoice status (app 1.2.1). */
class WriteOffIT extends OperationsTestBase {

    static final String REASON = "{\"reason\":\"Sinh viên đã thôi học, không liên lạc được\"}";

    @Autowired InvoiceService invoices;
    @Autowired PaymentService payments;
    @Autowired JobRunner jobs;

    long student;
    long booking;

    @BeforeEach
    void setUp() {
        student = student("SE180001", Gender.MALE);
        booking = booking(student, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_OUT");
    }

    long damage(long amount) {
        return invoices.createCharge(student, fall, booking, "DAMAGE", "Bồi thường hư hỏng tài sản khi trả phòng",
                BigDecimal.valueOf(amount), Instant.parse("2026-12-01T03:00:00Z"));
    }

    Map<String, Object> invoice(long id) {
        return jdbc.sql("SELECT * FROM invoices WHERE id = ?").param(id).query().singleRow();
    }

    long pay(long invoiceId, long amount) {
        return payments.receive("TEST", UUID.randomUUID().toString(), BigDecimal.valueOf(amount),
                (String) invoice(invoiceId).get("code"), clock.instant(), null).orElseThrow();
    }

    Map<String, Object> tx(long id) {
        return jdbc.sql("SELECT * FROM payment_transactions WHERE id = ?").param(id).query().singleRow();
    }

    // R5: TC-186
    @Test
    void unpaid_becomesCancelled_withNote() throws Exception {
        long inv = damage(300_000);
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(invoice(inv).get("status")).isEqualTo("CANCELLED");
        assertThat((String) invoice(inv).get("note")).contains("Xóa nợ: Sinh viên đã thôi học, không liên lạc được");
    }

    // R5: TC-187
    @Test
    void partial_amountCutToPaid_becomesPaid() throws Exception {
        long inv = damage(300_000);
        long tx = pay(inv, 100_000);
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isOk());
        assertThat(money(invoice(inv).get("amount"))).isEqualByComparingTo("100000");
        assertThat(invoice(inv).get("status")).isEqualTo("PAID");
        assertThat(invoice(inv).get("paid_at")).isNotNull();
        assertThat(money(tx(tx).get("refund_due"))).isZero(); // nothing paid goes back
    }

    @Test
    void shortReason_400() throws Exception {
        long inv = damage(300_000);
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", "{\"reason\":\"quá ngắn\"}")
                .andExpect(status().isBadRequest());
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", "{\"reason\":\"a                   \"}")
                .andExpect(status().isBadRequest()); // review: 20 characters only with the spaces
        assertThat(invoice(inv).get("status")).isEqualTo("UNPAID");
    }

    // R5: TC-190
    @Test
    void roomFeeInvoice_409() throws Exception {
        long inv = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, status, due_at, created_at)
                        VALUES (?, ?, 'REGISTRATION', 3000000, 'UNPAID', now(), now()) RETURNING id""")
                .params(student, spring).query(Long.class).single();
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        long paid = damage(300_000);
        pay(paid, 300_000);
        call(accountant, "POST", "/admin/invoices/" + paid + "/write-off", REASON).andExpect(status().isConflict());
    }

    @Test
    void clerk_403() throws Exception {
        long inv = damage(300_000);
        call(staff, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isForbidden());
        call(manager, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isForbidden());
    }

    @Test
    void lateTransfer_afterWriteOff_goesToRefund() throws Exception {
        long inv = damage(300_000);
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isOk());
        long tx = pay(inv, 300_000);
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("300000");
        assertThat(invoice(inv).get("status")).isEqualTo("CANCELLED");
    }

    @Test
    void audited_withBeforeAndAfter() throws Exception {
        long inv = damage(300_000);
        pay(inv, 100_000);
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isOk());
        Map<String, Object> row = jdbc.sql("""
                        SELECT target_type, target_id, before_state::text AS b, after_state::text AS a, reason FROM audit_log
                        WHERE action = 'INVOICE_WRITE_OFF'""").query().singleRow();
        assertThat(row.get("target_type")).isEqualTo("INVOICE");
        assertThat(row.get("target_id")).isEqualTo(String.valueOf(inv));
        assertThat((String) row.get("b")).contains("PARTIALLY_PAID").contains("300000");
        assertThat((String) row.get("a")).contains("\"PAID\"").contains("100000");
        assertThat((String) row.get("reason")).isEqualTo("Sinh viên đã thôi học, không liên lạc được");
    }

    @Test
    void writtenOff_stopsReminder() throws Exception {
        long inv = damage(300_000);
        call(accountant, "POST", "/admin/invoices/" + inv + "/write-off", REASON).andExpect(status().isOk());
        jobs.tick(clock.instant(), true);
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ?", student)).isZero();
    }
}
