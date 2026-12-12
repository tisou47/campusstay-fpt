package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec slice 8 §5 issue, tests 8, 10, 12. November 2026: room 101 has A (14 nights, moved out on the 15th) and B
 * (30); room 102 has A (16 nights from the 15th) and C (30). Both rooms are over quota.
 */
class UtilityIssueIT extends UtilityTestBase {

    long room101;
    long room102;
    long a;
    long b;
    long c;
    long p;

    @BeforeEach
    void setUp() {
        quota(r4, 50, 4);
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
        a = student("SE180001", Gender.MALE);
        b = student("SE180002", Gender.MALE);
        c = student("SE180003", Gender.MALE);
        long old = stay(a, bed(room101, "B1"), fall, "2026-09-07", "2026-11-15");
        jdbc.sql("UPDATE bookings SET status = 'TRANSFERRED' WHERE id = ?").param(old).update();
        jdbc.sql("""
                INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date, previous_booking_id)
                VALUES (?, ?, ?, 'CHECKED_IN', '2026-11-15', ?)""").params(a, bed(room102, "B1"), fall, old).update();
        stay(b, bed(room101, "B2"), fall, "2026-09-07", null);
        stay(c, bed(room102, "B2"), fall, "2026-09-07", null);
        p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1200, 100, 110);
        reading(p, room102, 2000, 2150, 200, 215);
    }

    List<Map<String, Object>> invoicesOf(long studentId) {
        return jdbc.sql("SELECT id, amount, term_id, due_at, kind FROM invoices WHERE student_id = ? AND kind = 'UTILITY'")
                .param(studentId).query().listOfRows();
    }

    @Test
    void issue_oneInvoicePerStudent_lineperRoom() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.elecPrice").value(3500)).andExpect(jsonPath("$.waterPrice").value(15000));
        assertThat(invoicesOf(a)).hasSize(1);
        assertThat(invoicesOf(b)).hasSize(1);
        assertThat(invoicesOf(c)).hasSize(1);
        long invoiceA = ((Number) invoicesOf(a).getFirst().get("id")).longValue();
        assertThat(count("SELECT count(*) FROM invoice_lines WHERE invoice_id = ? AND line_type = 'UTILITY'", invoiceA)).isEqualTo(2);
        assertThat(invoicesOf(a).getFirst().get("term_id")).isEqualTo(fall);
        assertThat(((java.sql.Timestamp) invoicesOf(a).getFirst().get("due_at")).toInstant())
                .isEqualTo(NOW.plus(10, ChronoUnit.DAYS));
        for (long room : new long[]{room101, room102}) {
            assertThat(count("""
                    SELECT coalesce(sum(sh.amount), 0)::bigint FROM utility_shares sh
                    WHERE sh.period_id = ? AND sh.room_id = ? AND sh.invoice_id IS NOT NULL""", p, room))
                    .isEqualTo(count("SELECT total::bigint FROM utility_room_results WHERE period_id = ? AND room_id = ?", p, room))
                    .isPositive();
        }
        assertThat(count("SELECT sum(amount)::bigint FROM invoices WHERE kind = 'UTILITY'"))
                .isEqualTo(count("SELECT sum(total)::bigint FROM utility_room_results WHERE period_id = ?", p));
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'UTILITY' AND utility_period_id = ?", p)).isEqualTo(3);
    }

    @Test
    void issue_sendsMail() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        clearInvocations(mailSender);
        issue(accountant, p).andExpect(status().isOk());
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(3)).send(mail.capture());
        assertThat(mail.getAllValues()).allSatisfy(m -> assertThat(m.getSubject()).isEqualTo("Hóa đơn điện nước tháng 11/2026"));
        assertThat(mail.getAllValues()).extracting(m -> m.getTo()[0])
                .containsExactlyInAnyOrder("se180001@fpt.edu.vn", "se180002@fpt.edu.vn", "se180003@fpt.edu.vn");
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE title = 'Hóa đơn điện nước tháng 11/2026' ORDER BY id")
                .query(String.class).list()).hasSize(3).allSatisfy(x -> assertThat(x).contains("₫", "Hạn thanh toán"));
    }

    @Test
    void issueTwice_409() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_ISSUED"));
        preview(accountant, p).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_ISSUED"));
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'UTILITY'")).isEqualTo(3);
    }

    @Test
    void issueWithoutPreview_422() throws Exception {
        issue(accountant, p).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PREVIEW_REQUIRED"));
    }

    @Test
    void editReadingAfterPreview_409StalePreview() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        save(staff, p, room101, "{\"elecPrev\":1000,\"elecCurr\":1250,\"waterPrev\":100,\"waterCurr\":110}")
                .andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'UTILITY'")).isZero();
    }

    @Test
    void checkOutAfterPreview_409StalePreview() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT', check_out_date = '2026-11-20' WHERE student_id = ?").param(b).update();
        issue(accountant, p).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
    }

    @Test
    void changePriceAfterPreview_409StalePreview() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        setting(SettingKey.ELEC_PRICE_PER_KWH, "4000");
        issue(accountant, p).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
    }

    @Test
    void priceChangeAfterIssue_invoicesUnchanged() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isOk());
        long before = count("SELECT sum(amount)::bigint FROM invoices WHERE kind = 'UTILITY'");
        setting(SettingKey.ELEC_PRICE_PER_KWH, "9000");
        call(accountant, "GET", PERIODS + "/" + p, null).andExpect(jsonPath("$.elecPrice").value(3500));
        assertThat(count("SELECT sum(amount)::bigint FROM invoices WHERE kind = 'UTILITY'")).isEqualTo(before);
        long invoiceB = ((Number) invoicesOf(b).getFirst().get("id")).longValue();
        call(token(b), "GET", "/me/invoices/" + invoiceB, null).andExpect(jsonPath("$.utility[0].elecPrice").value(3500));
    }

    @Test
    void zeroTotalRoom_noLine() throws Exception {
        jdbc.sql("UPDATE meter_readings SET elec_curr = 2010, water_curr = 201 WHERE room_id = ?").param(room102).update();
        preview(accountant, p).andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isOk());
        assertThat(invoicesOf(c)).isEmpty();
        long invoiceA = ((Number) invoicesOf(a).getFirst().get("id")).longValue();
        assertThat(count("SELECT count(*) FROM invoice_lines WHERE invoice_id = ?", invoiceA)).isEqualTo(1);
    }

    @Test
    void studentSeesBreakdown() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isOk());
        long invoiceA = ((Number) invoicesOf(a).getFirst().get("id")).longValue();
        call(token(a), "GET", "/me/invoices/" + invoiceA, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("UTILITY"))
                .andExpect(jsonPath("$.lines", hasSize(2)))
                .andExpect(jsonPath("$.utility", hasSize(2)))
                .andExpect(jsonPath("$.utility[0].room").value("DOM_A-101"))
                .andExpect(jsonPath("$.utility[0].nights").value(14))
                .andExpect(jsonPath("$.utility[0].roomNights").value(44))
                .andExpect(jsonPath("$.utility[0].elecUsed").value(200.0))
                .andExpect(jsonPath("$.utility[1].room").value("DOM_A-102"))
                .andExpect(jsonPath("$.utility[1].nights").value(16))
                .andExpect(jsonPath("$.utility[1].roomNights").value(46));
        call(token(b), "GET", "/me/invoices/" + invoiceA, null).andExpect(status().isNotFound());
    }

    @Test
    void utilityPaidByWebhook_paid() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        issue(accountant, p).andExpect(status().isOk());
        Map<String, Object> inv = jdbc.sql("SELECT id, code, amount FROM invoices WHERE student_id = ? AND kind = 'UTILITY'")
                .param(b).query().singleRow();
        long amount = ((Number) inv.get("amount")).longValue();
        webhook(1, 1000, "CK " + inv.get("code")).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(inv.get("id")).query(String.class).single())
                .isEqualTo("PARTIALLY_PAID");
        webhook(2, amount - 1000, "CK " + inv.get("code")).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(inv.get("id")).query(String.class).single())
                .isEqualTo("PAID");
    }

    @Test
    void staffIssues_403() throws Exception {
        preview(accountant, p).andExpect(status().isOk());
        issue(staff, p).andExpect(status().isForbidden());
        issue(manager, p).andExpect(status().isForbidden());
        issue(token(a), p).andExpect(status().isForbidden());
        preview(token(a), p).andExpect(status().isForbidden());
    }

    org.springframework.test.web.servlet.ResultActions webhook(long id, long amount, String content) throws Exception {
        clock.set(Instant.parse("2026-12-10T03:00:00Z"));
        return mvc.perform(post(API + "/payments/webhook/sepay").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Apikey " + SEPAY_KEY)
                .content("""
                        {"id":%d,"gateway":"MBBank","transactionDate":"2026-12-10 10:00:00","accountNumber":"0000000000",
                         "subAccount":"","code":null,"content":"%s","transferType":"in","description":"","transferAmount":%d,
                         "accumulated":0,"referenceCode":"FT%d"}""".formatted(id, content, amount, id)));
    }
}
