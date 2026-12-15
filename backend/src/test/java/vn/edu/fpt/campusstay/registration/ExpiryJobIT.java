package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobReport;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 5 §7 tests 1, 2, 3 and 7: the hold-expiry job. */
class ExpiryJobIT extends PaymentTestBase {

    static final Duration HOUR = Duration.ofHours(1);

    @Autowired JobRunner runner;

    long r4;

    @BeforeEach
    void types() {
        resetDeposit();
        r4 = roomType("R4", 4);
        room(buildingA, r4, "103", Gender.MALE);
        price(spring, r4, 2_000_000);
    }

    JobReport tick() {
        return runner.tick(clock.instant(), false);
    }

    long apply(String token, String group) throws Exception {
        return id(call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"group":%s}""".formatted(r4, group)).andExpect(status().isCreated()));
    }

    List<String> summaries(JobReport report) {
        return report.items().stream().map(JobReport.Item::summary).toList();
    }

    /** Lát 23 (V20): dropping the deposit line can leave an invoice PAID while its application still waits for payment. */
    void paidByV20(long app) {
        jdbc.sql("UPDATE invoices SET paid_amount = amount, status = 'PAID', paid_at = now() WHERE application_id = ?").param(app).update();
    }

    @Test
    void invoicePaidByMigration_holdLive_applicationMovesOn() throws Exception {
        long app = apply(token(student("SE180001", Gender.MALE)), "null");
        paidByV20(app);
        tick();
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
    }

    @Test
    void invoicePaidByMigration_holdLapsed_restoredNotRefunded() throws Exception {
        long app = apply(token(student("SE180001", Gender.MALE)), "null");
        paidByV20(app);
        clock.set(NOW.plus(HOUR.multipliedBy(30)));
        tick();
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(invoiceOf(app).get("status")).isEqualTo("PAID");
    }

    // R5: TC-156
    @Test
    void expiry_after25h_expiresCancelsInvoiceFreesSlotLeavesGroup() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long binhId = student("SE180003", Gender.MALE);
        long a = apply(an, "{\"create\":true}");
        String code = read(call(an, "GET", "/me/applications", null), "$[0].group.code");
        clock.set(NOW.plus(HOUR));
        long b = apply(token(binhId), "{\"code\":\"" + code + "\"}");
        long before = adminRemaining(spring, r4, Gender.MALE);

        clock.set(NOW.plus(HOUR.multipliedBy(24)).plusSeconds(1800)); // A lapsed, B still holds
        JobReport report = tick();

        assertThat(summaries(report)).containsExactly("1 đơn hết hạn, 1 hóa đơn bị hủy");
        assertThat(appStatus(a)).isEqualTo("EXPIRED");
        assertThat(jdbc.sql("SELECT expired_at FROM room_applications WHERE id = ?").param(a).query(java.sql.Timestamp.class)
                .single().toInstant()).isEqualTo(clock.instant());
        assertThat(invoiceOf(a)).containsEntry("status", "CANCELLED");
        assertThat(adminRemaining(spring, r4, Gender.MALE)).isEqualTo(before + 1);
        assertThat(jdbc.sql("SELECT group_id FROM room_applications WHERE id = ?").param(a).query(Long.class).optional()).isEmpty();
        assertThat(jdbc.sql("SELECT g.leader_student_id FROM roommate_groups g JOIN room_applications x ON x.group_id = g.id WHERE x.id = ?")
                .param(b).query(Long.class).single()).isEqualTo(binhId);
        assertThat(appStatus(b)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void partialThenExpired_invoiceCancelled_refundDueEqualsPaid() throws Exception {
        long a = apply(token(student("SE180001", Gender.MALE)), "null");
        pay(code(a), 1_000_000);

        clock.set(NOW.plus(HOUR.multipliedBy(25)));
        tick();

        assertThat(appStatus(a)).isEqualTo("EXPIRED");
        assertThat(invoiceOf(a)).containsEntry("status", "CANCELLED");
        assertThat(jdbc.sql("SELECT sum(refund_due) FROM payment_transactions WHERE invoice_id = ?").param(invoiceId(a))
                .query(java.math.BigDecimal.class).single()).isEqualByComparingTo("1000000");
    }

    /** Bug 27: all of the money goes back, so the invoice is no longer "Đã thanh toán". */
    @Test
    void latePaidInFull_studentHasNewerApplication_invoiceCancelledRefundAll() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long a = apply(an, "null");
        clock.set(NOW.plus(HOUR.multipliedBy(25)));
        tick();
        apply(an, "null"); // B replaces the lapsed A

        long tx = pay(code(a), 2_500_000);

        Map<String, Object> inv = invoiceOf(a);
        assertThat(inv).containsEntry("status", "CANCELLED");
        assertThat(inv.get("paid_at")).isNull();
        assertThat(money(inv.get("paid_amount"))).isEqualByComparingTo("2500000");
        assertThat(tx(tx)).containsEntry("result", "LATE");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("2500000");
        call(manager, "GET", "/admin/refund-queue", null).andExpect(jsonPath("$[0].id").value(tx))
                .andExpect(jsonPath("$[0].amount").value(2_500_000));
        call(manager, "GET", "/dashboard/revenue?termId=" + spring, null).andExpect(jsonPath("$.byKind.ROOM_FEE").value(0));
    }

    @Test
    void lateMoney_afterJobCancelledInvoice_slotLeft_restored() throws Exception {
        long a = apply(token(student("SE180001", Gender.MALE)), "null");
        clock.set(NOW.plus(HOUR.multipliedBy(25)));
        tick();
        assertThat(invoiceOf(a)).containsEntry("status", "CANCELLED");

        long tx = pay(code(a), 2_000_000);

        assertThat(appStatus(a)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(invoiceOf(a)).containsEntry("status", "PAID");
        assertThat(tx(tx)).containsEntry("result", "LATE");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("0");
    }

    @Test
    void lateMoney_afterJobCancelledInvoice_noSlot_lateHold() throws Exception {
        long r1 = roomType("R1", 1);
        room(buildingA, r1, "102", Gender.MALE);
        price(spring, r1, 1_000_000);
        long a = id(applyNew(token(student("SE180001", Gender.MALE)), r1).andExpect(status().isCreated()));
        clock.set(NOW.plus(HOUR.multipliedBy(25)));
        tick();
        applyNew(token(student("SE180002", Gender.MALE)), r1).andExpect(status().isCreated()); // takes the freed slot

        long tx = pay(code(a), 1_500_000);

        assertThat(appStatus(a)).isEqualTo("LATE_PAYMENT_HOLD");
        assertThat(invoiceOf(a)).containsEntry("status", "CANCELLED"); // all of it goes back (bug 27)
        assertThat(tx(tx)).containsEntry("result", "LATE");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("1500000");
    }

    /** Review finding 2: a short transfer on a job-cancelled invoice must not re-open it with nothing to refund. */
    @Test
    void shortMoney_afterJobCancelledInvoice_refundedInFull() throws Exception {
        long a = apply(token(student("SE180001", Gender.MALE)), "null");
        clock.set(NOW.plus(HOUR.multipliedBy(25)));
        tick();

        long tx = pay(code(a), 1_000_000);

        assertThat(tx(tx)).containsEntry("result", "LATE");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("1000000");
        assertThat(invoiceOf(a)).containsEntry("status", "CANCELLED");
        assertThat(appStatus(a)).isEqualTo("EXPIRED");
    }

    // R5: TC-138
    @Test
    void tickTwice_secondChangesNothing() throws Exception {
        long a = apply(token(student("SE180001", Gender.MALE)), "null");
        pay(code(a), 1_000_000);
        apply(token(student("SE180003", Gender.MALE)), "null");
        clock.set(NOW.plus(HOUR.multipliedBy(25)));
        assertThat(tick().items()).isNotEmpty();
        String snapshot = snapshot();

        JobReport second = tick();

        assertThat(second.items()).isEmpty();
        assertThat(snapshot()).isEqualTo(snapshot);
    }

    private String snapshot() {
        return jdbc.sql("""
                SELECT (SELECT string_agg(id || status || coalesce(expired_at::text, '') || coalesce(group_id::text, ''), ',' ORDER BY id) FROM room_applications)
                    || '|' || (SELECT string_agg(id || status || paid_amount, ',' ORDER BY id) FROM invoices)
                    || '|' || (SELECT string_agg(id || result || refund_due, ',' ORDER BY id) FROM payment_transactions)
                    || '|' || coalesce((SELECT string_agg(job_name || last_run_date, ',' ORDER BY job_name) FROM job_runs), '')""")
                .query(String.class).single();
    }
}
