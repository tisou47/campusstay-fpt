package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 8 §6, test 11: open UTILITY invoices are paid from the deposit at check-out, oldest first. */
class UtilityCheckOutIT extends UtilityTestBase {

    static final Instant LAST_DAY = Instant.parse("2026-12-31T03:00:00Z");

    long student;
    long booking;

    @BeforeEach
    void setUp() {
        student = student("SE180001", Gender.MALE);
        booking = booking(student, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        heldDeposit(student);
        clock.set(LAST_DAY);
    }

    long utilityInvoice(long amount, long paid) {
        long id = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, 'UTILITY', ?, ?, ?, now(), now()) RETURNING id""")
                .params(student, fall, amount, paid, paid > 0 ? "PARTIALLY_PAID" : "UNPAID").query(Long.class).single();
        jdbc.sql("INSERT INTO invoice_lines (invoice_id, line_type, description, amount) VALUES (?, 'UTILITY', 'Điện nước', ?)")
                .params(id, amount).update();
        return id;
    }

    Map<String, Object> invoice(long id) {
        return jdbc.sql("SELECT status, paid_amount, note, paid_at FROM invoices WHERE id = ?").param(id).query().singleRow();
    }

    String body(String extra) {
        return "{\"items\":%s,\"photoIds\":[]%s}".formatted(allOk(), extra == null ? "" : "," + extra);
    }

    @Test
    void debt120k_deposit500k_refund380k_invoicePaid() throws Exception {
        long inv = utilityInvoice(120_000, 0);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", body(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(120000))
                .andExpect(jsonPath("$.refundAmount").value(380000))
                .andExpect(jsonPath("$.damageInvoiceId").doesNotExist());
        assertThat(invoice(inv)).containsEntry("status", "PAID").containsEntry("note", "Trừ vào cọc khi trả phòng");
        assertThat(money(invoice(inv).get("paid_amount"))).isEqualByComparingTo("120000");
        assertThat(invoice(inv).get("paid_at")).isNotNull();
        assertThat(money(refunds(student).getFirst().get("amount"))).isEqualByComparingTo("380000");
        assertThat(count("SELECT unpaid_utility_amount::bigint FROM checkout_settlements WHERE booking_id = ?", booking))
                .isEqualTo(120_000);
    }

    @Test
    void partlyPaidInvoice_onlyRemainderDeducted() throws Exception {
        long inv = utilityInvoice(200_000, 80_000);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", body(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(120000)).andExpect(jsonPath("$.refundAmount").value(380000));
        assertThat(invoice(inv)).containsEntry("status", "PAID");
        assertThat(money(invoice(inv).get("paid_amount"))).isEqualByComparingTo("200000");
    }

    @Test
    void debtAboveDeposit_shortfallStaysOnInvoices_noNewInvoice() throws Exception {
        long older = utilityInvoice(400_000, 0);
        long newer = utilityInvoice(300_000, 0);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", body(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(500000)).andExpect(jsonPath("$.refundAmount").value(0))
                .andExpect(jsonPath("$.damageInvoiceAmount").value(0));
        assertThat(invoice(older)).containsEntry("status", "PAID");
        assertThat(invoice(newer)).containsEntry("status", "PARTIALLY_PAID").containsEntry("note", "Trừ vào cọc khi trả phòng");
        assertThat(money(invoice(newer).get("paid_amount"))).isEqualByComparingTo("100000");
        assertThat(count("SELECT count(*) FROM invoices WHERE student_id = ?", student)).isEqualTo(2);
        assertThat(refunds(student)).isEmpty();
    }

    @Test
    void damagePlusUtility_damageFirst() throws Exception {
        long inv = utilityInvoice(100_000, 0);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out",
                        body("\"damageAmount\":600000,\"damageReason\":\"Vỡ kính cửa sổ\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(0)).andExpect(jsonPath("$.refundAmount").value(0))
                .andExpect(jsonPath("$.damageInvoiceAmount").value(100000));
        assertThat(invoice(inv)).containsEntry("status", "UNPAID");
        assertThat(count("SELECT amount::bigint FROM invoices WHERE student_id = ? AND kind = 'DAMAGE'", student)).isEqualTo(100_000);
    }

    @Test
    void continuing_noDeduction() throws Exception {
        booking(student, bed(room(r4, "201", Gender.MALE), "B1"), spring, "ASSIGNED");
        long inv = utilityInvoice(120_000, 0);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", body(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.continuing").value(true)).andExpect(jsonPath("$.unpaidUtilityAmount").value(0));
        assertThat(invoice(inv)).containsEntry("status", "UNPAID");
        assertThat(jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(student).query(String.class).single())
                .isEqualTo("HELD");
    }

    @Test
    void preview_showsDeductionWithoutWriting() throws Exception {
        long inv = utilityInvoice(120_000, 0);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out/preview", body(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(120000)).andExpect(jsonPath("$.refundAmount").value(380000));
        assertThat(invoice(inv)).containsEntry("status", "UNPAID");
        assertThat(count("SELECT count(*) FROM payment_transactions")).isZero();
    }

    /** Bug 47 (BA 5.3 A): what the deposit pays is an internal DEPOSIT transaction on the invoice. */
    @Test
    void depositPaysUtility_recordsDepositTransaction() throws Exception {
        long inv = utilityInvoice(200_000, 80_000);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", body(null)).andExpect(status().isOk());

        Map<String, Object> tx = jdbc.sql("""
                        SELECT gateway, gateway_tx_id, invoice_id, amount, result, refund_due, received_at, content
                        FROM payment_transactions""").query().singleRow();
        assertThat(tx).containsEntry("gateway", "DEPOSIT").containsEntry("gateway_tx_id", "CO" + booking + "-" + inv)
                .containsEntry("result", "MATCHED").containsEntry("content", "Trừ vào cọc khi trả phòng");
        assertThat(((Number) tx.get("invoice_id")).longValue()).isEqualTo(inv);
        assertThat(money(tx.get("amount"))).isEqualByComparingTo("120000");
        assertThat(money(tx.get("refund_due"))).isZero();
        assertThat(((java.sql.Timestamp) tx.get("received_at")).toInstant()).isEqualTo(LAST_DAY);
        call(accountant, "GET", "/admin/refund-queue", null)
                .andExpect(jsonPath("$[?(@.source == 'TRANSACTION')]").isEmpty());
        call(accountant, "GET", "/admin/payments/transactions?result=UNMATCHED", null).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void forcedLeaveBeforeCheckIn_utilityDeductedFromDeposit() throws Exception {
        long reserved = student("SE180002", Gender.MALE, "RESERVED");
        long assigned = booking(reserved, bed(room(r4, "301", Gender.MALE), "B1"), spring, "ASSIGNED");
        jdbc.sql("INSERT INTO deposits (student_id, amount, status, created_at) VALUES (?, 500000, 'HELD', now())")
                .param(reserved).update();
        long inv = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, status, due_at, created_at)
                        VALUES (?, ?, 'UTILITY', 50000, 'UNPAID', now(), now()) RETURNING id""")
                .params(reserved, fall).query(Long.class).single();
        call(staff, "POST", "/admin/bookings/" + assigned + "/check-out", body(null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(50000)).andExpect(jsonPath("$.refundAmount").value(450000));
        assertThat(invoice(inv)).containsEntry("status", "PAID");
    }
}
