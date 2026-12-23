package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 2026-12-23 doi-soat-ngan-hang: the bank statement against the transfers recorded here. Today is 2026-12-09. */
class ReconciliationIT extends PaymentTestBase {

    static final long TOTAL = 3_000_000;
    static final String HEADER = "Ngày giao dịch;Mã giao dịch;Ghi nợ;Ghi có;Nội dung\n";
    static final String NOTE = "{\"note\":\"Tiền điện của văn phòng, không phải của KTX\"}";
    static final String RUNS = "/admin/reconciliations";

    String accountant;
    String manager;
    long invoice;
    String code;
    long app;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.sql("TRUNCATE bank_reconciliations, bank_reconciliation_items").update();
        resetDeposit();
        long r4 = roomType("R4", 4);
        room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, TOTAL);
        accountant = bearer(Role.ACCOUNTANT);
        manager = bearer(Role.DORM_MANAGER);
        app = id(applyNew(token(student("SE180001", Gender.MALE)), r4).andExpect(status().isCreated()));
        invoice = invoiceId(app);
        code = code(app);
    }

    ResultActions upload(String who, String rows, String from, String to) throws Exception {
        return mvc.perform(multipart(API + RUNS)
                .file(new MockMultipartFile("file", "sao-ke.csv", "text/csv", (HEADER + rows).getBytes(StandardCharsets.UTF_8)))
                .param("from", from).param("to", to).header("Authorization", who));
    }

    ResultActions upload(String rows) throws Exception {
        return upload(accountant, rows, "2026-12-01", "2026-12-09").andExpect(status().isCreated());
    }

    ResultActions act(String who, long item, String what, String body) throws Exception {
        return call(who, "POST", RUNS + "/items/" + item + "/" + what, body);
    }

    String into(long invoiceId) {
        return "{\"invoiceId\":" + invoiceId + "}";
    }

    long item(String kind) {
        return jdbc.sql("SELECT max(id) FROM bank_reconciliation_items WHERE kind = ?").param(kind).query(Long.class).single();
    }

    String itemStatus(long id) {
        return jdbc.sql("SELECT status FROM bank_reconciliation_items WHERE id = ?").param(id).query(String.class).single();
    }

    long sepay(String id, String reference, long amount, String content, String at) {
        return payments.receive("SEPAY", id, BigDecimal.valueOf(amount), content, Instant.parse(at),
                "{\"referenceCode\":\"" + reference + "\"}").orElseThrow();
    }

    /** What the accountant records by hand, through the student's report. */
    void byHand(String who, String reference) throws Exception {
        call(token(jdbc.sql("SELECT student_id FROM invoices WHERE id = ?").param(invoice).query(Long.class).single()), "POST",
                "/me/invoices/" + invoice + "/payment-report", "{\"amount\":3000000,\"transferredOn\":\"2026-12-08\"}").andExpect(status().isCreated());
        long report = jdbc.sql("SELECT max(id) FROM payment_reports").query(Long.class).single();
        call(who, "POST", "/admin/payment-reports/" + report + "/record", """
                {"reference":"%s","amount":3000000,"receivedOn":"2026-12-08"}""".formatted(reference)).andExpect(status().isOk());
    }

    @Test
    void comparesAndKeepsOnlyTheDifferences() throws Exception {
        sepay("1", "ft 1", 100, "x", "2026-12-08T02:00:00Z");
        long differs = sepay("2", "FT2", 200, "y", "2026-12-08T02:00:00Z");
        long ghost = sepay("3", "FT3", 300, "z", "2026-12-08T02:00:00Z");
        upload("08/12/2026;FT1;;100;x\n08/12/2026;FT2;;250;y\n07/12/2026;FT4;;3.000.000;SEVQR " + code
                + "\n07/12/2026;FT5;50.000;;phi\n20/11/2026;FT6;;1;cu\n")
                .andExpect(jsonPath("$.run.matched").value(1)).andExpect(jsonPath("$.run.outgoing").value(1))
                .andExpect(jsonPath("$.run.outside").value(1)).andExpect(jsonPath("$.run.open").value(3))
                .andExpect(jsonPath("$.run.missing").value(1)).andExpect(jsonPath("$.run.notInBank").value(1))
                .andExpect(jsonPath("$.run.amountDiffers").value(1)).andExpect(jsonPath("$.run.fileName").value("sao-ke.csv"))
                .andExpect(jsonPath("$.run.firstDay").value("2026-11-20")).andExpect(jsonPath("$.run.lastDay").value("2026-12-08"))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[?(@.kind == 'MISSING')].suggestedInvoiceId").value((int) invoice))
                .andExpect(jsonPath("$.items[?(@.kind == 'MISSING')].suggestedInvoiceCode").value(code))
                .andExpect(jsonPath("$.items[?(@.kind == 'AMOUNT_DIFFERS')].transaction.id").value((int) differs))
                .andExpect(jsonPath("$.items[?(@.kind == 'AMOUNT_DIFFERS')].bankAmount").value(250))
                .andExpect(jsonPath("$.items[?(@.kind == 'NOT_IN_BANK')].transaction.id").value((int) ghost));
        assertThat(jdbc.sql("SELECT count(*) FROM bank_reconciliation_items").query(Long.class).single()).isEqualTo(3);
        long run = jdbc.sql("SELECT max(id) FROM bank_reconciliations").query(Long.class).single();
        call(manager, "GET", RUNS, null).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].open").value(3));
        call(manager, "GET", RUNS + "/" + run, null).andExpect(jsonPath("$.items", hasSize(3)));
        call(manager, "GET", RUNS + "/999999", null).andExpect(status().isNotFound());
        call(manager, "GET", RUNS + "/template", null).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"mau-sao-ke.xlsx\""));
    }

    @Test
    void recordingAMissingTransfer_paysTheInvoice_andSepayLaterAddsNothing() throws Exception {
        upload("07/12/2026;FT4;;3.000.000;SEVQR " + code + "\n");
        long item = item("MISSING");
        act(accountant, item, "record", into(invoice)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.transaction.invoiceCode").value(code))
                .andExpect(jsonPath("$.transaction.result").value("MATCHED"));
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        act(accountant, item, "record", into(invoice)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_DECIDED"));
        assertThat(payments.receive("SEPAY", "9", BigDecimal.valueOf(TOTAL), "SEVQR " + code, clock.instant(), "{\"referenceCode\":\"FT4\"}")).isEmpty();
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("3000000");
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'TRANSACTION_RECORD'").query(Long.class).single()).isPositive();
        upload("07/12/2026;FT4;;3.000.000;SEVQR " + code + "\n").andExpect(jsonPath("$.run.matched").value(1)).andExpect(jsonPath("$.items", hasSize(0)));
    }

    /** The bank and SePay may give one transfer two references. */
    @Test
    void sepayLaterUnderAnotherReference_waitsForAPerson() throws Exception {
        upload("07/12/2026;FT4;;1.000.000;SEVQR " + code + "\n");
        act(accountant, item("MISSING"), "record", into(invoice)).andExpect(status().isOk());
        long late = sepay("9", "MBVCB.1", 1_000_000, "SEVQR " + code, "2026-12-08T02:00:00Z");
        assertThat(jdbc.sql("SELECT result || chr(32) || note FROM payment_transactions WHERE id = ?").param(late).query(String.class).single())
                .startsWith("UNMATCHED ").contains("FT4", code);
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("1000000");
        // Another amount, or another day, is another transfer.
        sepay("10", "MBVCB.2", 500_000, "SEVQR " + code, "2026-12-08T02:00:00Z");
        sepay("11", "MBVCB.3", 1_000_000, "SEVQR " + code, "2026-12-09T02:00:00Z");
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("2500000");
    }

    @Test
    void sepayAfterTheComparisonUnderAnotherReference_mustBeComparedAgain() throws Exception {
        String row = "07/12/2026;FT4;;1.000.000;SEVQR " + code + "\n";
        upload(row);
        long item = item("MISSING");
        clock.set(clock.instant().plusSeconds(60));
        sepay("9", "MBVCB.1", 1_000_000, "SEVQR " + code, "2026-12-07T02:00:00Z");
        act(accountant, item, "record", into(invoice)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("COMPARE_AGAIN"));
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("1000000");
        upload(row).andExpect(jsonPath("$.run.matched").value(1)).andExpect(jsonPath("$.items", hasSize(0)));
    }

    /** Recorded late on 30/11, dated 01/12 by the bank: one difference, whichever month is compared. */
    @Test
    void aDifferenceAcrossMidnight_isOneInBothRanges() throws Exception {
        sepay("1", "FT1", 200, "x", "2026-11-30T16:50:00Z");
        String row = "01/12/2026;FT1;;190;x\n";
        upload(accountant, row, "2026-11-01", "2026-11-30").andExpect(status().isCreated()).andExpect(jsonPath("$.run.amountDiffers").value(1));
        long november = item("AMOUNT_DIFFERS");
        upload(row).andExpect(jsonPath("$.run.open").value(1));
        assertThat(itemStatus(november)).isEqualTo("REPLACED");
        act(manager, item("AMOUNT_DIFFERS"), "close", NOTE).andExpect(status().isOk());
        upload(accountant, row, "2026-11-01", "2026-11-30").andExpect(jsonPath("$.run.open").value(0))
                .andExpect(jsonPath("$.items[0].status").value("CLOSED"));
        upload(row).andExpect(jsonPath("$.run.open").value(0));
    }

    @Test
    void twoAccountantsAtOnce_recordOnce() throws Exception {
        upload("07/12/2026;FT4;;1.000.000;SEVQR " + code + "\n");
        long item = item("MISSING");
        Callable<Integer> press = () -> act(accountant, item, "record", into(invoice)).andReturn().getResponse().getStatus();
        assertThat(PaymentReportConcurrencyIT.together(List.of(press, press))).containsExactlyInAnyOrder(200, 409);
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("1000000");
    }

    @Test
    void whatCannotBeRecorded() throws Exception {
        sepay("3", "FT3", 300, "z", "2026-12-08T02:00:00Z");
        upload("07/12/2026;;;500;khong ma\n");
        act(accountant, item("MISSING"), "record", into(invoice)).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NO_REFERENCE"));
        act(accountant, item("NOT_IN_BANK"), "record", into(invoice)).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_MISSING"));
        upload("07/12/2026;FT9;;500;x\n08/12/2026;FT3;;300;z\n");
        long missing = item("MISSING");
        act(accountant, missing, "record", into(999_999)).andExpect(status().isNotFound());
        // It arrived by SePay after the comparison.
        sepay("4", "FT9", 500, "x", "2026-12-07T02:00:00Z");
        act(accountant, missing, "record", into(invoice)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRANSACTION_EXISTS"));
        assertThat(itemStatus(missing)).isEqualTo("OPEN");
    }

    @Test
    void whoRecordedByHand_cannotCloseTheirOwn() throws Exception {
        byHand(accountant, "KHONGCO");
        upload("07/12/2026;FT9;;500;x\n");
        long item = item("NOT_IN_BANK");
        act(accountant, item, "close", NOTE).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("OWN_RECORD"));
        call(accountant, "GET", RUNS + "/" + jdbc.sql("SELECT max(id) FROM bank_reconciliations").query(Long.class).single(), null)
                .andExpect(jsonPath("$.items[?(@.kind == 'NOT_IN_BANK')].own").value(true))
                .andExpect(jsonPath("$.items[?(@.kind == 'MISSING')].own").value(false));
        act(manager, item, "close", "{\"note\":\"  ngắn   \"}").andExpect(status().isBadRequest());
        act(manager, item, "close", NOTE).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.note").value("Tiền điện của văn phòng, không phải của KTX"));
        act(manager, item, "close", NOTE).andExpect(status().isConflict());
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'RECONCILIATION_CLOSE'").query(Long.class).single()).isPositive();
    }

    /** The file is then this person's word against their own record, so the comparison says so to every reader. */
    @Test
    void whoComparesTheTransfersTheyRecorded_isPointedOut() throws Exception {
        byHand(accountant, "FT4");
        sepay("5", "FT5", 100, "x", "2026-12-08T02:00:00Z");
        String rows = "08/12/2026;FT4;;3.000.000;SEVQR " + code + "\n08/12/2026;FT5;;100;x\n";
        upload(rows).andExpect(jsonPath("$.run.matched").value(2)).andExpect(jsonPath("$.run.ownMatched").value(1));
        call(manager, "GET", RUNS, null).andExpect(jsonPath("$[0].ownMatched").value(1));
        upload(manager, rows, "2026-12-01", "2026-12-09").andExpect(status().isCreated())
                .andExpect(jsonPath("$.run.matched").value(2)).andExpect(jsonPath("$.run.ownMatched").value(0));
    }

    @Test
    void comparingAgain_replacesTheOpenOnes_andKeepsTheClosedOnes() throws Exception {
        String two = "07/12/2026;FT8;;800;van phong\n07/12/2026;FT9;;900;khac\n";
        upload(two);
        List<Long> first = jdbc.sql("SELECT id FROM bank_reconciliation_items ORDER BY id").query(Long.class).list();
        act(accountant, first.getFirst(), "close", NOTE).andExpect(status().isOk());
        upload(two).andExpect(jsonPath("$.run.open").value(1)).andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[?(@.status == 'CLOSED')].bankReference").value("FT8"));
        assertThat(itemStatus(first.getFirst())).isEqualTo("CLOSED");
        assertThat(itemStatus(first.getLast())).isEqualTo("REPLACED");
        // Outside the new range nothing is replaced.
        upload(accountant, "08/12/2026;Z;;1;z\n", "2026-12-08", "2026-12-09").andExpect(status().isCreated());
        assertThat(jdbc.sql("SELECT count(*) FROM bank_reconciliation_items WHERE status = 'OPEN' AND bank_reference = 'FT9'").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void twoLinesExactlyAlike_areNotClosedByAnEarlierNote() throws Exception {
        upload("07/12/2026;;;800;tien\n");
        act(accountant, item("MISSING"), "close", NOTE).andExpect(status().isOk());
        upload("07/12/2026;;;800;tien\n07/12/2026;;;800;tien\n").andExpect(jsonPath("$.run.open").value(2));
    }

    @Test
    void ranges_files_andRoles() throws Exception {
        String row = "07/12/2026;FT8;;800;x\n";
        upload(accountant, row, "2026-12-09", "2026-12-08").andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_RANGE"));
        upload(accountant, row, "2026-12-01", "2026-12-10").andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_RANGE"));
        upload(accountant, row, "2025-12-01", "2026-12-09").andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_RANGE"));
        upload(accountant, "x;FT8;;800;x\n", "2026-12-01", "2026-12-09").andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_FILE"));
        assertThat(jdbc.sql("SELECT count(*) FROM bank_reconciliations").query(Long.class).single()).isZero();
        upload(manager, row, "2026-12-01", "2026-12-09").andExpect(status().isCreated()).andExpect(jsonPath("$.items[0].suggestedInvoiceId").value(nullValue()));
        long item = item("MISSING");
        act(manager, item, "record", into(invoice)).andExpect(status().isForbidden());
        for (String who : List.of(bearer(Role.DORM_STAFF), token(student("SE180002", Gender.MALE)))) {
            upload(who, row, "2026-12-01", "2026-12-09").andExpect(status().isForbidden());
            call(who, "GET", RUNS, null).andExpect(status().isForbidden());
            call(who, "GET", RUNS + "/template", null).andExpect(status().isForbidden());
            act(who, item, "close", NOTE).andExpect(status().isForbidden());
        }
    }

    @Test
    void theTodoCountsOpenOnes_forWhoMayHandleThem() throws Exception {
        upload("07/12/2026;FT8;;800;x\n07/12/2026;FT9;;900;y\n");
        act(manager, item("MISSING"), "close", NOTE).andExpect(status().isOk());
        for (String who : List.of(accountant, manager)) {
            List<Integer> count = read(call(who, "GET", "/dashboard/todo", null), "$[?(@.key == 'RECONCILIATION')].count");
            assertThat(count).containsExactly(1);
        }
        List<Integer> staff = read(call(bearer(Role.DORM_STAFF), "GET", "/dashboard/todo", null), "$[?(@.key == 'RECONCILIATION')].count");
        assertThat(staff).isEmpty();
    }
}
