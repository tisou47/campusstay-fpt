package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 9 tests 2, 3, 10 and 14: the SePay webhook over HTTP, manual matching and refunds by the accountant. */
class WebhookIT extends PaymentTestBase {

    static final String KEY = "Apikey " + SEPAY_KEY;
    static final long TOTAL = 3_000_000;

    long r4;
    String accountant;

    @BeforeEach
    void setUp() {
        resetDeposit();
        r4 = roomType("R4", 4);
        room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, 3_000_000); // no deposit since lát 23: the room alone is TOTAL
        accountant = bearer(Role.ACCOUNTANT);
    }

    static String sepay(long id, String type, long amount, String content) {
        return """
                {"id":%d,"gateway":"MBBank","transactionDate":"2026-12-09 10:00:00","accountNumber":"0000000000",
                 "subAccount":"","code":null,"content":"%s","transferType":"%s","description":"","transferAmount":%d,
                 "accumulated":0,"referenceCode":"FT%d"}""".formatted(id, content, type, amount, id);
    }

    ResultActions webhook(String authorization, String body) throws Exception {
        var request = post(API + "/payments/webhook/sepay").contentType(MediaType.APPLICATION_JSON).content(body);
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return mvc.perform(request);
    }

    long transactions() {
        return jdbc.sql("SELECT count(*) FROM payment_transactions").query(Long.class).single();
    }

    long application(String studentCode) throws Exception {
        return id(applyNew(token(student(studentCode, Gender.MALE)), r4).andExpect(status().isCreated()));
    }

    // R5: TC-027
    @Test
    void missingOrWrongKey_is401_andWritesNothing_rightKeyIs200() throws Exception {
        long app = application("SE180001");
        String body = sepay(1, "in", TOTAL, code(app));
        webhook(null, body).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        webhook("Apikey wrong", body).andExpect(status().isUnauthorized());
        webhook("Bearer " + SEPAY_KEY, body).andExpect(status().isUnauthorized());
        assertThat(transactions()).isZero();

        webhook(KEY, body).andExpect(status().isOk()).andExpect(content().json("{\"success\":true}"));
        assertThat(transactions()).isEqualTo(1);
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
    }

    // R5: TC-028
    @Test
    void outOfRangeAmount_longOrNulId_nulElsewhere_are400_andWriteNothing() throws Exception {
        webhook(KEY, sepay(51, "in", 1_000_000_000_000L, "x")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        webhook(KEY, sepay(52, "in", 1_000, "x").replace("\"id\":52", "\"id\":\"" + "9".repeat(101) + "\""))
                .andExpect(status().isBadRequest());
        webhook(KEY, sepay(53, "in", 1_000, "x").replace("\"id\":53", "\"id\":\"AB\\u0000C\""))
                .andExpect(status().isBadRequest());
        webhook(KEY, sepay(54, "in", 1_000, "x").replace("\"description\":\"\"", "\"description\":\"x\\u0000y\""))
                .andExpect(status().isBadRequest());
        assertThat(transactions()).isZero();
    }

    @Test
    void nulInContent_isDropped_andTheMoneyKept() throws Exception {
        long app = application("SE180001");
        webhook(KEY, sepay(55, "in", 1_000_000, "SEVQR " + code(app) + "\\u0000 abc")).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT content FROM payment_transactions").query(String.class).single())
                .isEqualTo("SEVQR " + code(app) + " abc");
        assertThat(jdbc.sql("SELECT raw->>'content' FROM payment_transactions").query(String.class).single())
                .isEqualTo("SEVQR " + code(app) + " abc");
        assertThat(jdbc.sql("SELECT result FROM payment_transactions").query(String.class).single()).isEqualTo("UNDERPAID");
    }

    // R5: TC-025
    @Test
    void sameTransactionTwice_isRecordedOnce() throws Exception {
        long app = application("SE180001");
        String body = sepay(7, "in", 1_000_000, "thanh toan " + code(app));
        webhook(KEY, body).andExpect(status().isOk());
        webhook(KEY, body).andExpect(status().isOk()).andExpect(content().json("{\"success\":true}"));
        assertThat(transactions()).isEqualTo(1);
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("1000000");
        assertThat(jdbc.sql("SELECT count(*) FROM notifications").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void sameTransactionTwiceInParallel_isRecordedOnce_without500() throws Exception {
        long app = application("SE180001");
        String body = sepay(8, "in", 1_000_000, code(app));
        List<MvcResult> results = PaymentIT.race(List.of(
                () -> webhook(KEY, body).andReturn(), () -> webhook(KEY, body).andReturn()));
        assertThat(results).allSatisfy(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
        assertThat(transactions()).isEqualTo(1);
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("1000000");
    }

    // R5: TC-184
    @Test
    void differentTransactionsInParallel_onOneInvoice_accumulate() throws Exception {
        long app = application("SE180001");
        List<MvcResult> results = PaymentIT.race(List.of(
                () -> webhook(KEY, sepay(21, "in", 1_000_000, code(app))).andReturn(),
                () -> webhook(KEY, sepay(22, "in", 2_000_000, code(app))).andReturn()));
        assertThat(results).allSatisfy(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("3000000");
        assertThat(invoiceOf(app)).containsEntry("status", "PAID");
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
    }

    @Test
    void moneyOut_isIgnored_malformedIs400() throws Exception {
        webhook(KEY, sepay(9, "out", 1_000, "rut tien")).andExpect(status().isOk()).andExpect(content().json("{\"success\":true}"));
        webhook(KEY, sepay(10, "in", 0, "x")).andExpect(status().isBadRequest());
        webhook(KEY, "{\"transferType\":\"in\",\"transferAmount\":5}").andExpect(status().isBadRequest());
        webhook(KEY, sepay(10, "in", 1_000, "x").replace("\"transferType\":\"in\",", ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertThat(transactions()).isZero();
    }

    @Test
    void unmatchedContents_are200_andTheAccountantMatchesByHand() throws Exception {
        long app = application("SE180001");
        webhook(KEY, sepay(11, "in", TOTAL, "chuyen tien phong ktx")).andExpect(status().isOk());
        webhook(KEY, sepay(12, "in", TOTAL, "CS99999999")).andExpect(status().isOk());
        webhook(KEY, sepay(13, "in", TOTAL, code(app) + " va CS99999999")).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT result FROM payment_transactions ORDER BY id").query(String.class).list())
                .containsExactly("UNMATCHED", "UNMATCHED", "UNMATCHED");
        assertThat(appStatus(app)).isEqualTo("PENDING_PAYMENT");

        long tx = jdbc.sql("SELECT id FROM payment_transactions WHERE gateway_tx_id = '11'").query(Long.class).single();
        call(accountant, "GET", "/admin/payments/transactions?result=UNMATCHED", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        call(bearer(Role.DORM_STAFF), "POST", "/admin/payments/transactions/" + tx + "/match", """
                {"invoiceId":%d}""".formatted(invoiceId(app))).andExpect(status().isForbidden());

        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/match", """
                {"invoiceId":%d}""".formatted(invoiceId(app)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("MATCHED"))
                .andExpect(jsonPath("$.invoiceCode").value(code(app)))
                .andExpect(jsonPath("$.matchedAt").isNotEmpty());
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(tx(tx).get("matched_by")).isNotNull();

        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/match", """
                {"invoiceId":%d}""".formatted(invoiceId(app)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_UNMATCHED"));
    }

    @Test
    void overpayment_isListedToRefund_andTheAccountantRecordsTheRefund() throws Exception {
        long app = application("SE180001");
        webhook(KEY, sepay(31, "in", TOTAL + 150_000, code(app))).andExpect(status().isOk());
        long tx = jdbc.sql("SELECT id FROM payment_transactions").query(Long.class).single();
        call(accountant, "GET", "/admin/payments/transactions?refundPending=true", null)
                .andExpect(jsonPath("$.items[0].id").value(tx))
                .andExpect(jsonPath("$.items[0].refundDue").value(150_000));

        String refund = """
                {"refundedOn":"2026-12-08","reference":"FT999","note":"Chuyển lại qua MB"}""";
        call(bearer(Role.DORM_STAFF), "POST", "/admin/payments/transactions/" + tx + "/refund", refund)
                .andExpect(status().isForbidden());
        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/refund", refund).andExpect(status().isOk())
                .andExpect(jsonPath("$.refundedAt").isNotEmpty())
                .andExpect(jsonPath("$.refundNote").value("Mã tham chiếu: FT999. Chuyển lại qua MB"));
        assertThat(tx(tx).get("refunded_by")).isNotNull();
        call(accountant, "GET", "/admin/payments/transactions?refundPending=true", null).andExpect(jsonPath("$.total").value(0));
        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/refund", refund)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOTHING_TO_REFUND"));
    }

    @Test
    void overpaidRefunded_thenCancelled_queueShowsTheRest() throws Exception {
        long app = application("SE180001");
        webhook(KEY, sepay(32, "in", TOTAL + 100_000, code(app))).andExpect(status().isOk());
        long tx = jdbc.sql("SELECT id FROM payment_transactions").query(Long.class).single();
        String refund = """
                {"refundedOn":"2026-12-08","reference":"FT1"}""";
        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/refund", refund).andExpect(status().isOk());

        call(manager, "POST", "/admin/applications/" + app + "/cancel", "{\"reason\":\"Thôi học\"}").andExpect(status().isOk());

        call(accountant, "GET", "/admin/refund-queue", null)
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].source").value("TRANSACTION"))
                .andExpect(jsonPath("$[0].id").value(tx))
                .andExpect(jsonPath("$[0].amount").value(TOTAL));
        call(accountant, "GET", "/admin/payments/transactions?refundPending=true", null).andExpect(jsonPath("$.total").value(1));
        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/refund", """
                {"refundedOn":"2026-12-09","reference":"FT2"}""").andExpect(status().isOk())
                .andExpect(jsonPath("$.refundedAmount").value(TOTAL + 100_000));
        call(accountant, "GET", "/admin/refund-queue", null).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(0)));
    }

    @Test
    void staffSeeInvoices_studentsOnlyTheirOwn_simulatorIsAbsentOutsideDemo() throws Exception {
        long app = application("SE180001");
        String binh = token(student("SE180002", Gender.MALE));
        webhook(KEY, sepay(41, "in", 1_000_000, code(app))).andExpect(status().isOk());

        call(bearer(Role.DORM_STAFF), "GET", "/admin/invoices?q=SE180001", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].status").value("PARTIALLY_PAID"));
        call(bearer(Role.DORM_STAFF), "GET", "/admin/invoices/" + invoiceId(app), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.transactions[0].result").value("UNDERPAID"))
                .andExpect(jsonPath("$.simulateEnabled").value(false));
        call(binh, "GET", "/me/invoices/" + invoiceId(app), null).andExpect(status().isNotFound());
        call(binh, "GET", "/admin/invoices", null).andExpect(status().isForbidden());
        call(accountant, "POST", "/demo/payments/simulate", """
                {"invoiceCode":"%s","amount":1000}""".formatted(code(app))).andExpect(status().isNotFound());
    }
}
