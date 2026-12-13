package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 9 §9 tests 3–6: revenue as cash received (7.1 A), debts, the CSV. */
class DashboardMoneyIT extends OperationsTestBase {

    long invoice(long studentId, long termId, String kind, long amount, long paid, String status, Instant due) {
        return jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(studentId, termId, kind, amount, paid, status, ts(due), ts(NOW.minus(Duration.ofDays(5))))
                .query(Long.class).single();
    }

    void tx(Long invoiceId, long amount, Instant at, String result) {
        jdbc.sql("""
                        INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, invoice_id, result, created_at)
                        VALUES ('DEMO', gen_random_uuid()::text, ?, 'CS', ?, ?, ?, ?)""")
                .params(amount, ts(at), invoiceId, result, ts(at)).update();
    }

    void refund(long studentId, long bookingId, String kind, long amount, Instant refundedAt) {
        jdbc.sql("INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at, refunded_at) VALUES (?, ?, ?, ?, 'x', ?, ?)")
                .params(studentId, bookingId, kind, amount, ts(NOW.minus(Duration.ofDays(2))), refundedAt == null ? null : ts(refundedAt))
                .update();
    }

    long stay(String code) {
        long s = student(code, Gender.MALE);
        long room = room(r4, "1" + code.substring(code.length() - 2), Gender.MALE);
        booking(s, bed(room, "B1"), fall, "CHECKED_IN");
        return s;
    }

    long bookingOf(long studentId) {
        return jdbc.sql("SELECT id FROM bookings WHERE student_id = ?").param(studentId).query(Long.class).single();
    }

    // ---------------------------------------------------------------- revenue

    @Test
    void revenue_cashMinusDecidedRefunds_unmatchedIgnored() throws Exception {
        long s = stay("SE180001");
        long inv = invoice(s, fall, "REGISTRATION", 3_000_000, 3_000_000, "PAID", NOW);
        tx(inv, 3_000_000, NOW.minus(Duration.ofDays(3)), "MATCHED");
        tx(null, 1_000_000, NOW.minus(Duration.ofDays(3)), "UNMATCHED");
        refund(s, bookingOf(s), "ROOM_FEE", 500_000, NOW.minus(Duration.ofDays(1)));
        refund(s, bookingOf(s), "ROOM_FEE", 200_000, null); // decided, not yet sent: subtracted all the same (BA 5.4 A)

        call(accountant, "GET", "/dashboard/revenue?termId=" + fall, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2_300_000))
                .andExpect(jsonPath("$.byKind.ROOM_FEE").value(2_300_000))
                .andExpect(jsonPath("$.pendingRefund").value(200_000))
                .andExpect(jsonPath("$.byKind.UTILITY").value(0));
        // Another term's revenue does not leak in.
        call(accountant, "GET", "/dashboard/revenue?termId=" + spring, null).andExpect(jsonPath("$.total").value(0));
    }

    /** Bug 57: a late payment decided to go back is never revenue, before or after the accountant sends it. */
    @Test
    void revenue_pendingRefund_notRevenue_countedInItsMonth() throws Exception {
        long s = stay("SE180005");
        long inv = invoice(s, fall, "REGISTRATION", 3_000_000, 3_000_000, "CANCELLED", NOW);
        tx(inv, 3_000_000, Instant.parse("2026-11-15T03:00:00Z"), "LATE");
        jdbc.sql("UPDATE payment_transactions SET refund_due = amount WHERE invoice_id = ?").param(inv).update();
        long tx = jdbc.sql("SELECT id FROM payment_transactions WHERE invoice_id = ?").param(inv).query(Long.class).single();

        call(accountant, "GET", "/dashboard/revenue?termId=" + fall + "&months=2", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.byKind.ROOM_FEE").value(0))
                .andExpect(jsonPath("$.months[0].month").value("2026-11"))
                .andExpect(jsonPath("$.months[0].amount").value(0))
                .andExpect(jsonPath("$.pendingRefund").value(3_000_000));

        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/refund", """
                {"refundedOn":"2026-12-09","reference":"FT9"}""").andExpect(status().isOk());

        call(accountant, "GET", "/dashboard/revenue?termId=" + fall + "&months=2", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.byKind.ROOM_FEE").value(0))
                .andExpect(jsonPath("$.months[0].amount").value(0))
                .andExpect(jsonPath("$.months[1].amount").value(0))
                .andExpect(jsonPath("$.pendingRefund").value(0));
    }

    /** Review (V20): a deposit refunded to a student with no booking has no term; the revenue still loads and counts it. */
    @Test
    void revenue_refundWithoutBooking_noError() throws Exception {
        long s = student("SE180009", Gender.MALE);
        jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, NULL, 'DEPOSIT', 500000, 'Hoàn cọc: KTX bỏ thu cọc', ?)""").params(s, ts(NOW)).update();
        call(accountant, "GET", "/dashboard/revenue", null).andExpect(status().isOk());
    }

    /**
     * BA 14/12/2026: a deposit was never revenue. The deposit taken through a registration invoice comes off room fee
     * in its own term and month, its refund (old or V20) is not taken off again, and what it paid on an invoice
     * (gateway DEPOSIT, bug 55) is revenue of that invoice's kind. Total as before lát 23 PR 2: 3,120,000.
     */
    @Test
    void revenue_oldDeposit_notRevenue_refundNotSubtracted() throws Exception {
        long s = stay("SE180002");
        long reg = invoice(s, fall, "REGISTRATION", 3_500_000, 3_500_000, "PAID", NOW);
        tx(reg, 3_500_000, NOW.minus(Duration.ofDays(30)), "MATCHED");
        jdbc.sql("INSERT INTO deposits (student_id, invoice_id, amount, status, created_at, settled_at) VALUES (?, ?, 500000, 'SETTLED', ?, ?)")
                .params(s, reg, ts(NOW.minus(Duration.ofDays(30))), ts(NOW)).update();
        long util = invoice(s, fall, "UTILITY", 120_000, 120_000, "PAID", NOW);
        jdbc.sql("""
                        INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, invoice_id, result, created_at)
                        VALUES ('DEPOSIT', 'CO1-1', 120000, 'Trừ vào cọc khi trả phòng', ?, ?, 'MATCHED', ?)""")
                .params(ts(NOW), util, ts(NOW)).update();
        refund(s, bookingOf(s), "DEPOSIT", 380_000, null);

        call(manager, "GET", "/dashboard/revenue?termId=" + fall, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3_120_000))
                .andExpect(jsonPath("$.byKind.ROOM_FEE").value(3_000_000))
                .andExpect(jsonPath("$.byKind.UTILITY").value(120_000))
                .andExpect(jsonPath("$.deposits").doesNotExist());
    }

    /** BA 14/12/2026: V20 turns held deposits into refunds in the deploy term; that term's room fee does not drop. */
    @Test
    void revenue_v20DepositRefund_deployTermUnchanged() throws Exception {
        long s = stay("SE180003");
        long reg = invoice(s, fall, "REGISTRATION", 3_000_000, 3_000_000, "PAID", NOW);
        tx(reg, 3_000_000, NOW.minus(Duration.ofDays(1)), "MATCHED");
        refund(s, bookingOf(s), "DEPOSIT", 500_000, null); // what V20 writes for a held deposit
        jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, NULL, 'DEPOSIT', 500000, 'Hoàn cọc: KTX bỏ thu cọc', ?)""").params(s, ts(NOW)).update();

        call(accountant, "GET", "/dashboard/revenue?termId=" + fall + "&months=1", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3_000_000))
                .andExpect(jsonPath("$.byKind.ROOM_FEE").value(3_000_000))
                .andExpect(jsonPath("$.months[0].amount").value(3_000_000))
                .andExpect(jsonPath("$.pendingRefund").value(1_000_000));
    }


    /** Paid 3,500,000 (deposit included), cancelled, everything sent back: no revenue. */
    @Test
    void revenue_cancelledPaidRegistration_refundedInFull_zero() throws Exception {
        long s = student("SE180009", Gender.MALE);
        long inv = invoice(s, fall, "REGISTRATION", 3_500_000, 3_500_000, "CANCELLED", NOW);
        tx(inv, 3_500_000, NOW.minus(Duration.ofDays(3)), "MATCHED");
        jdbc.sql("UPDATE payment_transactions SET refund_due = amount, refunded_amount = amount, refunded_at = ? WHERE invoice_id = ?")
                .params(ts(NOW.minus(Duration.ofDays(1))), inv).update();

        call(accountant, "GET", "/dashboard/revenue?termId=" + fall, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.byKind.ROOM_FEE").value(0));
    }

    @Test
    void revenue_monthByVietnamTime() throws Exception {
        long s = stay("SE180004");
        long inv = invoice(s, fall, "UTILITY", 1_000_000, 1_000_000, "PAID", NOW);
        tx(inv, 1_000_000, Instant.parse("2026-10-31T16:30:00Z"), "MATCHED"); // 23:30 on 31/10 in Vietnam

        call(manager, "GET", "/dashboard/revenue?months=6", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.months.length()").value(6))
                .andExpect(jsonPath("$.months[0].month").value("2026-07"))
                .andExpect(jsonPath("$.months[5].month").value("2026-12"))
                .andExpect(jsonPath("$.months[3].month").value("2026-10"))
                .andExpect(jsonPath("$.months[3].amount").value(1_000_000))
                .andExpect(jsonPath("$.months[4].amount").value(0));
        call(manager, "GET", "/dashboard/revenue?months=0", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_MONTHS"));
    }

    // ---------------------------------------------------------------- debts

    @Test
    void debts_partialCancelledOverdueStaying() throws Exception {
        long s1 = stay("SE180011");
        long s2 = student("SE180012", Gender.MALE);
        invoice(s1, fall, "ROOM_DIFF", 1_000_000, 400_000, "PARTIALLY_PAID", NOW.plus(Duration.ofDays(2)));
        invoice(s2, fall, "UTILITY", 300_000, 0, "UNPAID", NOW.minus(Duration.ofDays(3)));
        invoice(s2, fall, "DAMAGE", 999_000, 0, "CANCELLED", NOW.minus(Duration.ofDays(3)));

        call(accountant, "GET", "/dashboard/debts", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(900_000))
                .andExpect(jsonPath("$.overdue").value(300_000))
                .andExpect(jsonPath("$.notDue").value(600_000))
                .andExpect(jsonPath("$.byKind.ROOM_DIFF").value(600_000))
                .andExpect(jsonPath("$.debtors.total").value(2))
                .andExpect(jsonPath("$.debtors.items[0].studentCode").value("SE180011"))
                .andExpect(jsonPath("$.debtors.items[0].amount").value(600_000))
                .andExpect(jsonPath("$.debtors.items[0].staying").value(true))
                .andExpect(jsonPath("$.debtors.items[0].oldestOverdueDays").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.debtors.items[1].invoiceCount").value(1))
                .andExpect(jsonPath("$.debtors.items[1].oldestOverdueDays").value(3))
                .andExpect(jsonPath("$.debtors.items[1].staying").value(false));
        call(accountant, "GET", "/dashboard/debts?staying=true", null)
                .andExpect(jsonPath("$.debtors.items[*].studentCode").value(org.hamcrest.Matchers.contains("SE180011")));
        call(accountant, "GET", "/dashboard/debts?staying=false", null)
                .andExpect(jsonPath("$.total").value(300_000))
                .andExpect(jsonPath("$.debtors.items[*].studentCode").value(org.hamcrest.Matchers.contains("SE180012")));
        call(accountant, "GET", "/dashboard/debts?kind=UTILITY", null).andExpect(jsonPath("$.total").value(300_000));
        call(accountant, "GET", "/dashboard/debts?overdue=false", null).andExpect(jsonPath("$.total").value(600_000));
        call(accountant, "GET", "/dashboard/debts?kind=FOO", null).andExpect(status().isUnprocessableContent());

        clock.set(NOW.plus(Duration.ofDays(3))); // past the first invoice's due date
        call(accountant, "GET", "/dashboard/debts", null)
                .andExpect(jsonPath("$.overdue").value(900_000))
                .andExpect(jsonPath("$.notDue").value(0));
    }

    /** A registration invoice of an application in {@code status} (ux_invoices_application: one per application). */
    long registration(String code, String appStatus, long amount, long paid, String invoiceStatus, Instant due) {
        long s = student(code, Gender.MALE);
        long app = jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', ?, ?, ?) RETURNING id""")
                .params(s, spring, r4, appStatus, ts(due), ts(NOW.minus(Duration.ofDays(1)))).query(Long.class).single();
        jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, application_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, ?, 'REGISTRATION', ?, ?, ?, ?, ?)""")
                .params(s, spring, app, amount, paid, invoiceStatus, ts(due), ts(NOW.minus(Duration.ofDays(1)))).update();
        return s;
    }

    /** BA: an unpaid hold is not a debt (not paying only loses the hold); only a committed application's invoice is. */
    @Test
    void debts_registrationHolds_notDebt() throws Exception {
        registration("SE180031", "PENDING_PAYMENT", 3_500_000, 0, "UNPAID", NOW.minus(Duration.ofHours(1))); // hold past due, job not run yet
        registration("SE180032", "PENDING_PAYMENT", 3_500_000, 1_000_000, "PARTIALLY_PAID", NOW.plus(Duration.ofHours(12))); // short, in the hold
        registration("SE180033", "EXPIRED", 3_500_000, 1_000_000, "PARTIALLY_PAID", NOW.minus(Duration.ofDays(1))); // late and short
        registration("SE180034", "PAID_WAITING_ALLOCATION", 3_500_000, 3_000_000, "PARTIALLY_PAID", NOW.minus(Duration.ofDays(1)));
        long u = student("SE180035", Gender.MALE);
        invoice(u, fall, "UTILITY", 200_000, 0, "UNPAID", NOW.minus(Duration.ofDays(1)));

        call(accountant, "GET", "/dashboard/debts", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(700_000))
                .andExpect(jsonPath("$.overdue").value(700_000))
                .andExpect(jsonPath("$.byKind.REGISTRATION").value(500_000))
                .andExpect(jsonPath("$.debtors.total").value(2))
                .andExpect(jsonPath("$.debtors.items[*].studentCode")
                        .value(org.hamcrest.Matchers.contains("SE180034", "SE180035")));
        String csv = call(accountant, "GET", "/dashboard/debts.csv", null).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).contains("SE180034", "SE180035").doesNotContain("SE180031", "SE180032", "SE180033");
        String todo = call(manager, "GET", "/dashboard/todo", null).andReturn().getResponse().getContentAsString();
        assertThat(com.jayway.jsonpath.JsonPath.<List<Number>>read(todo, "$[?(@.key == 'OVERDUE_INVOICES')].count")
                .getFirst().longValue()).isEqualTo(2);
    }

    @Test
    void csv_bomHeaderVietnameseAndFormulaGuard() throws Exception {
        long s1 = stay("SE180021");
        long s2 = student("SE180022", Gender.MALE);
        jdbc.sql("UPDATE students SET full_name = '=HYPERLINK(\"http://x\",\"bấm\")' WHERE id = ?").param(s2).update();
        jdbc.sql("UPDATE students SET full_name = 'Nguyễn Văn Ánh' WHERE id = ?").param(s1).update();
        invoice(s1, fall, "UTILITY", 500_000, 0, "UNPAID", NOW.minus(Duration.ofDays(2)));
        invoice(s2, fall, "UTILITY", 100_000, 0, "UNPAID", NOW.plus(Duration.ofDays(2)));

        byte[] body = call(manager, "GET", "/dashboard/debts.csv", null).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("text/csv")))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("cong-no.csv")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(Arrays.copyOf(body, 3)).containsExactly(0xEF, 0xBB, 0xBF);
        String[] lines = new String(body, 3, body.length - 3, StandardCharsets.UTF_8).split("\r\n");
        assertThat(lines[0]).isEqualTo("MSSV,Họ tên,Số hóa đơn,Tổng nợ,Quá hạn lâu nhất (ngày),Tình trạng");
        assertThat(lines[1]).isEqualTo("SE180021,Nguyễn Văn Ánh,1,500000,2,Đang ở");
        assertThat(lines[2]).isEqualTo("SE180022,\"'=HYPERLINK(\"\"http://x\"\",\"\"bấm\"\")\",1,100000,,Đã rời");
    }

    /** Lát 23, lỗi 53: quá hạn chưa đủ 24 giờ vẫn là 1 ngày. */
    @Test
    void debtor_overdueLessThan24h_showsOneDay() throws Exception {
        long s = student("SE180013", Gender.MALE);
        invoice(s, fall, "UTILITY", 300_000, 0, "UNPAID", NOW.minus(Duration.ofHours(2)));
        call(accountant, "GET", "/dashboard/debts", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.debtors.items[0].oldestOverdueDays").value(1));
    }
}
