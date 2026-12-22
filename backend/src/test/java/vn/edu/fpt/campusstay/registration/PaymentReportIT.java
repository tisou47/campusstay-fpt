package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 2026-12-23 bao-da-chuyen-khoan: the student says the money left, the accountant finds it. Hold 24 h, report hold 24 h. */
class PaymentReportIT extends PaymentTestBase {

    static final long TOTAL = 3_000_000;
    static final String REASON = "{\"reason\":\"Không thấy khoản này trên sao kê\"}";

    @Autowired JobRunner runner;

    long r4;
    long studentId;
    String student;
    String accountant;
    long app;
    long invoice;

    @BeforeEach
    void setUp() throws Exception {
        resetDeposit();
        r4 = roomType("R4", 4);
        room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, TOTAL);
        accountant = bearer(Role.ACCOUNTANT);
        studentId = student("SE180001", Gender.MALE);
        student = token(studentId);
        app = id(applyNew(student, r4).andExpect(status().isCreated()));
        invoice = invoiceId(app);
    }

    ResultActions send(long amount, String on, String reference) throws Exception {
        return call(student, "POST", "/me/invoices/" + invoice + "/payment-report", """
                {"amount":%d,"transferredOn":"%s","reference":%s}""".formatted(amount, on,
                reference == null ? "null" : "\"" + reference + "\""));
    }

    long reported(String reference) throws Exception {
        send(TOTAL, "2026-12-09", reference).andExpect(status().isCreated());
        return jdbc.sql("SELECT max(id) FROM payment_reports").query(Long.class).single();
    }

    ResultActions reject(long id) throws Exception {
        return call(accountant, "POST", "/admin/payment-reports/" + id + "/reject", REASON);
    }

    ResultActions record(long id, String reference, long amount) throws Exception {
        return call(accountant, "POST", "/admin/payment-reports/" + id + "/record", """
                {"reference":"%s","amount":%d,"receivedOn":"2026-12-09"}""".formatted(reference, amount));
    }

    Instant hold() {
        return jdbc.sql("SELECT hold_expires_at FROM room_applications WHERE id = ?").param(app).query(Timestamp.class)
                .single().toInstant();
    }

    String reportStatus(long id) {
        return jdbc.sql("SELECT status FROM payment_reports WHERE id = ?").param(id).query(String.class).single();
    }

    BigDecimal paid() {
        return money(invoiceOf(app).get("paid_amount"));
    }

    void sepay(String id, long amount, String content, String reference) {
        payments.receive("SEPAY", id, BigDecimal.valueOf(amount), content, clock.instant(),
                "{\"referenceCode\":\"" + reference + "\"}");
    }

    Instant at(int hours) {
        return NOW.plus(Duration.ofHours(hours));
    }

    // ---------------------------------------------------------------- the student reports

    @Test
    void report_paysNothing_keepsThePlaceLonger_once() throws Exception {
        clock.set(at(20));
        send(TOTAL, "2026-12-09", " ft123 ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.report.status").value("WAITING"))
                .andExpect(jsonPath("$.report.reference").value("FT123"))
                .andExpect(jsonPath("$.canReport").value(false));
        assertThat(paid()).isEqualByComparingTo("0");
        assertThat(hold()).isEqualTo(at(44));
        assertThat(((Timestamp) invoiceOf(app).get("due_at")).toInstant()).isEqualTo(at(44));

        send(TOTAL, "2026-12-09", null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REPORT_WAITING"));

        // Rejected with 1 h of the old deadline left: at least 2 h stay; a second report adds none.
        clock.set(at(23));
        long first = jdbc.sql("SELECT id FROM payment_reports").query(Long.class).single();
        reject(first).andExpect(status().isNoContent());
        assertThat(hold()).isEqualTo(at(25));
        send(TOTAL, "2026-12-09", null).andExpect(status().isCreated());
        assertThat(hold()).isEqualTo(at(25));
    }

    @Test
    void reportEarly_thenRejected_leavesTheDeadlineAsItWas() throws Exception {
        long id = reported(null); // now + 24 h is the deadline already
        assertThat(hold()).isEqualTo(at(24));
        reject(id).andExpect(status().isNoContent());
        assertThat(hold()).isEqualTo(at(24));
    }

    @Test
    void rejectedAfterTheOldDeadline_leavesTwoHours_andTheJobWaitsForThem() throws Exception {
        clock.set(at(23));
        long id = reported(null);
        clock.set(at(30));
        reject(id).andExpect(status().isNoContent());
        assertThat(hold()).isEqualTo(at(32));
        runner.tick(clock.instant(), true);
        assertThat(appStatus(app)).isEqualTo("PENDING_PAYMENT");
        clock.set(at(32));
        runner.tick(clock.instant(), true);
        assertThat(appStatus(app)).isEqualTo("EXPIRED");
    }

    @Test
    void reportAfterTheDeadline_isKept_butGivesNoPlaceBack() throws Exception {
        clock.set(at(25)); // the job has not run yet
        long id = reported(null);
        assertThat(hold()).isEqualTo(at(24));
        runner.tick(clock.instant(), true);
        assertThat(appStatus(app)).isEqualTo("EXPIRED");
        assertThat(reportStatus(id)).isEqualTo("WAITING");
        reject(id).andExpect(status().isNoContent());

        // Cancelled for the deadline with nothing paid: still reportable for 7 days.
        call(student, "GET", "/me/invoices/" + invoice, null).andExpect(jsonPath("$.canReport").value(true));
        clock.set(at(25 + 7 * 24));
        call(student, "GET", "/me/invoices/" + invoice, null).andExpect(jsonPath("$.canReport").value(false));
        send(TOTAL, "2026-12-09", null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_PAYABLE"));
    }

    @Test
    void threeRejections_sendTheStudentToTheOffice() throws Exception {
        for (int i = 0; i < 3; i++) {
            reject(reported(null)).andExpect(status().isNoContent());
        }
        send(TOTAL, "2026-12-09", null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTACT_OFFICE"));
        call(student, "GET", "/me/invoices/" + invoice, null).andExpect(jsonPath("$.canReport").value(false))
                .andExpect(jsonPath("$.report.status").value("REJECTED"))
                .andExpect(jsonPath("$.report.rejectReason").value("Không thấy khoản này trên sao kê"));
    }

    @Test
    void badInput_paidInvoice_andOtherStudents_areRefused() throws Exception {
        send(TOTAL, "2026-12-10", null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_DATE"));
        send(TOTAL, "2025-12-08", null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_DATE"));
        send(TOTAL, "-4712-01-01", null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_DATE"));
        send(0, "2026-12-09", null).andExpect(status().isBadRequest());
        send(TOTAL, "2026-12-09", "x".repeat(61)).andExpect(status().isBadRequest());
        call(token(student("SE180002", Gender.MALE)), "POST", "/me/invoices/" + invoice + "/payment-report", """
                {"amount":1,"transferredOn":"2026-12-09"}""").andExpect(status().isNotFound());
        pay(code(app), TOTAL);
        send(TOTAL, "2026-12-09", null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_PAYABLE"));
        assertThat(jdbc.sql("SELECT count(*) FROM payment_reports").query(Long.class).single()).isZero();
    }

    // ---------------------------------------------------------------- the accountant

    @Test
    void list_suggestsUnmatchedTransfers_sameCodeFirst_andTodoCounts() throws Exception {
        sepay("1", TOTAL, "chuyen tien phong", "FT1");       // same amount, same day
        sepay("2", 500_000, "chuyen tien phong", "FT777");   // same bank code
        sepay("3", 400_000, "chuyen tien phong", "FT3");     // neither
        jdbc.sql("UPDATE payment_transactions SET received_at = received_at - interval '10 days' WHERE gateway_tx_id = '2'").update();
        long id = reported("FT777");

        call(accountant, "GET", "/admin/payment-reports?status=WAITING", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].studentCode").value("SE180001"))
                .andExpect(jsonPath("$[0].holdExpiresAt").isNotEmpty())
                .andExpect(jsonPath("$[0].suggestions", hasSize(2)))
                .andExpect(jsonPath("$[0].suggestions[0].gatewayTxId").value("2"))
                .andExpect(jsonPath("$[0].suggestions[1].gatewayTxId").value("1"));
        for (String who : List.of(accountant, manager)) {
            List<Integer> count = read(call(who, "GET", "/dashboard/todo", null), "$[?(@.key == 'PAYMENT_REPORT')].count");
            assertThat(count).containsExactly(1);
        }
        List<Integer> staff = read(call(bearer(Role.DORM_STAFF), "GET", "/dashboard/todo", null), "$[?(@.key == 'PAYMENT_REPORT')].count");
        assertThat(staff).isEmpty();

        reject(id).andExpect(status().isNoContent());
        call(accountant, "GET", "/admin/payment-reports?status=WAITING", null).andExpect(jsonPath("$", hasSize(0)));
        call(accountant, "GET", "/admin/payment-reports?status=DECIDED", null).andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].suggestions", hasSize(0)));
        assertThat(jdbc.sql("SELECT count(*) FROM notifications WHERE student_id = ? AND body LIKE '%Không thấy khoản này%'")
                .param(studentId).query(Long.class).single()).isEqualTo(1);
        reject(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_DECIDED"));
    }

    @Test
    void whoMayDoWhat() throws Exception {
        long id = reported(null);
        String staff = bearer(Role.DORM_STAFF);
        String record = "{\"reference\":\"FT9\",\"amount\":3000000,\"receivedOn\":\"2026-12-09\"}";
        call(staff, "GET", "/admin/payment-reports?status=WAITING", null).andExpect(status().isOk());
        call(student, "GET", "/admin/payment-reports?status=WAITING", null).andExpect(status().isForbidden());
        call(staff, "POST", "/admin/payment-reports/" + id + "/reject", REASON).andExpect(status().isForbidden());
        call(staff, "POST", "/admin/payment-reports/" + id + "/record", record).andExpect(status().isForbidden());
        call(manager, "POST", "/admin/payment-reports/" + id + "/record", record).andExpect(status().isForbidden());
        call(manager, "POST", "/admin/payment-reports/" + id + "/reject", "{\"reason\":\"  ngắn   \"}").andExpect(status().isBadRequest());
        call(manager, "POST", "/admin/payment-reports/" + id + "/reject", REASON).andExpect(status().isNoContent());
    }

    // ---------------------------------------------------------------- money closes the report

    @Test
    void sepayLate_orMatchedByHand_closesTheReport() throws Exception {
        long id = reported(null);
        pay(code(app), 1_000_000); // short: the money is here all the same
        assertThat(reportStatus(id)).isEqualTo("RECEIVED");
        long second = reported(null);
        long tx = pay("khong co ma", 2_000_000);
        assertThat(reportStatus(second)).isEqualTo("WAITING");
        call(manager, "POST", "/admin/payments/transactions/" + tx + "/match", "{\"invoiceId\":" + invoice + "}").andExpect(status().isOk());
        assertThat(reportStatus(second)).isEqualTo("RECEIVED");
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
    }

    @Test
    void recordByHand_paysTheInvoice_andTheSameTransferFromSepayAddsNothing() throws Exception {
        long id = reported("FT55");
        record(id, " ft55 ", TOTAL).andExpect(status().isOk()).andExpect(jsonPath("$.gateway").value("MANUAL"))
                .andExpect(jsonPath("$.gatewayTxId").value("FT55")).andExpect(jsonPath("$.result").value("MATCHED"));
        assertThat(reportStatus(id)).isEqualTo("RECEIVED");
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'TRANSACTION_RECORD'").query(Long.class).single()).isPositive();

        sepay("900", TOTAL, "SEVQR " + code(app), "FT55");
        sepay("900", TOTAL, "SEVQR " + code(app), "FT55"); // SePay's own retry
        assertThat(paid()).isEqualByComparingTo("3000000");
        Map<String, Object> only = jdbc.sql("SELECT gateway, gateway_tx_id, refund_due FROM payment_transactions").query().singleRow();
        assertThat(only).containsEntry("gateway", "SEPAY").containsEntry("gateway_tx_id", "900");
        assertThat(money(only.get("refund_due"))).isEqualByComparingTo("0");
    }

    @Test
    void sepayWithTheSameCodeButAnotherAmount_waitsForTheAccountant() throws Exception {
        record(reported(null), "FT55", 1_000_000).andExpect(status().isOk());
        sepay("901", 2_000_000, "SEVQR " + code(app), "FT55");
        assertThat(paid()).isEqualByComparingTo("1000000");
        assertThat(jdbc.sql("SELECT note FROM payment_transactions WHERE gateway = 'SEPAY' AND result = 'UNMATCHED'")
                .query(String.class).single()).contains("FT55");
    }

    /** Recorded on the wrong student's row: SePay's content names the right one, so the accountant must see it. */
    @Test
    void sepayNamesAnotherInvoiceThanTheHandRecord_waitsForTheAccountant() throws Exception {
        long other = id(applyNew(token(student("SE180002", Gender.MALE)), r4).andExpect(status().isCreated()));
        record(reported(null), "FT9", TOTAL).andExpect(status().isOk());
        sepay("903", TOTAL, "SEVQR " + code(other), "FT9");
        assertThat(money(invoiceOf(other).get("paid_amount"))).isEqualByComparingTo("0");
        assertThat(paid()).isEqualByComparingTo("3000000");
        assertThat(jdbc.sql("SELECT note FROM payment_transactions WHERE gateway = 'SEPAY' AND result = 'UNMATCHED'")
                .query(String.class).single()).contains("FT9", code(app), code(other));
    }

    @Test
    void spacesInsideTheCode_areTheSameCode_andTheCodeCanBeSearched() throws Exception {
        record(reported("FT 263 431"), "FT 263 431", TOTAL).andExpect(status().isOk()).andExpect(jsonPath("$.gatewayTxId").value("FT263431"));
        call(accountant, "GET", "/admin/payments/transactions?q=ft263431", null).andExpect(jsonPath("$.items", hasSize(1)));
        sepay("904", TOTAL, "SEVQR " + code(app), "FT263431");
        assertThat(jdbc.sql("SELECT count(*) FROM payment_transactions").query(Long.class).single()).isEqualTo(1);
        call(accountant, "GET", "/admin/payments/transactions?q=ft263431", null).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].gatewayTxId").value("904"));
    }

    @Test
    void recordingACodeAlreadyThere_orADecidedReport_isRefused() throws Exception {
        sepay("902", TOTAL, "khong co ma", "FT66");
        long id = reported("FT66");
        record(id, "ft66", TOTAL).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRANSACTION_EXISTS"));
        call(accountant, "POST", "/admin/payment-reports/" + id + "/record", """
                {"reference":"FT67","amount":1,"receivedOn":"2026-12-10"}""").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_DATE"));
        pay(code(app), TOTAL); // arrives while the form is open
        record(id, "FT67", TOTAL).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_DECIDED"));
        assertThat(paid()).isEqualByComparingTo("3000000");
    }

    @Test
    void theHoldRanOutWhileWaiting_recordedMoneyTakesTheLatePath() throws Exception {
        long id = reported(null);
        clock.set(at(25));
        runner.tick(clock.instant(), true);
        assertThat(appStatus(app)).isEqualTo("EXPIRED");
        record(id, "FT70", TOTAL).andExpect(status().isOk()).andExpect(jsonPath("$.result").value("LATE"));
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION"); // a place is left
        assertThat(reportStatus(id)).isEqualTo("RECEIVED");
        call(student, "GET", "/me/invoices/" + invoice, null).andExpect(jsonPath("$.payment").value(nullValue()));
    }
}
