package vn.edu.fpt.campusstay.privacy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 2026-12-23 quyen-rieng-tu 5.1, 5.2: the notice, and the student's own data as a file. */
class PrivacyIT extends OperationsTestBase {

    long a;
    long b;
    long bookingA;

    @BeforeEach
    void students() {
        a = student("SE170001", Gender.MALE);
        b = student("SE170002", Gender.MALE);
        long room = room(r4, "101", Gender.MALE);
        bookingA = booking(a, bed(room, "B1"), fall, "CHECKED_IN");
        booking(b, bed(room, "B2"), fall, "CHECKED_IN");
    }

    @Test
    void notice_isRememberedPerVersion_andBlocksNothing() throws Exception {
        call(token(a), "GET", "/me/profile", null).andExpect(status().isOk());
        call(token(a), "GET", "/me/privacy", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.noticeVersion").value("2026-12-2"))
                .andExpect(jsonPath("$.readVersion").value(nullValue())).andExpect(jsonPath("$.erasure").value(nullValue()));
        call(token(a), "POST", "/me/privacy/notice", "{\"version\":\"2025-01\"}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOTICE_OUTDATED"));
        for (int i = 0; i < 2; i++) { // pressing twice is fine
            call(token(a), "POST", "/me/privacy/notice", "{\"version\":\"2026-12-2\"}").andExpect(status().isNoContent());
        }
        call(token(a), "GET", "/me/privacy", null).andExpect(jsonPath("$.readVersion").value("2026-12-2"))
                .andExpect(jsonPath("$.readAt").value("2026-12-09T03:00:00Z"));
        call(token(b), "GET", "/me/privacy", null).andExpect(jsonPath("$.readVersion").value(nullValue()));
        call(manager, "GET", "/me/privacy", null).andExpect(status().isForbidden());
    }

    @Test
    void export_hasEverythingOfTheStudent_andNothingOfOthers() throws Exception {
        call(token(a), "PUT", "/me/refund-account", "{\"bankBin\":\"970436\",\"accountNo\":\"0123456789\",\"holderName\":\"CHU TK A\"}").andExpect(status().isOk());
        call(token(b), "PUT", "/me/refund-account", "{\"bankBin\":\"970436\",\"accountNo\":\"9999999999\",\"holderName\":\"CHU TK B\"}").andExpect(status().isOk());
        jdbc.sql("UPDATE students SET lifestyle = '{\"SLEEP\": 4}' WHERE id = ?").param(a).update();
        for (long s : new long[]{a, b}) {
            String own = s == a ? "CUA-A" : "CUA-B";
            long inv = jdbc.sql("""
                            INSERT INTO invoices (student_id, term_id, kind, amount, status, created_at)
                            VALUES (?, ?, 'DAMAGE', 100000, 'UNPAID', now()) RETURNING id""").params(s, fall).query(Long.class).single();
            jdbc.sql("INSERT INTO invoice_lines (invoice_id, line_type, description, amount) VALUES (?, 'DAMAGE', ?, 100000)")
                    .params(inv, "dong-" + own).update();
            jdbc.sql("""
                            INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, invoice_id, result, created_at)
                            VALUES ('SEPAY', ?, 50000, ?, now(), ?, 'UNDERPAID', now())""").params(own, "ck-" + own, inv).update();
            jdbc.sql("""
                            INSERT INTO payment_reports (invoice_id, student_id, amount, transferred_on, reference, created_at)
                            VALUES (?, ?, 50000, '2026-12-09', ?, now())""").params(inv, s, "bao-" + own).update();
            jdbc.sql("INSERT INTO notifications (student_id, title, body, created_at) VALUES (?, 'x', ?, now())").params(s, "tb-" + own).update();
        }
        // B asked A to swap beds: A sees the request, not B's name, code or reason.
        jdbc.sql("""
                        INSERT INTO room_change_requests (kind, term_id, student_id, booking_id, bed_space_id, partner_student_id,
                            partner_booking_id, partner_bed_space_id, reason, status, respond_by, created_at, updated_at)
                        SELECT 'SWAP', bb.term_id, bb.student_id, bb.id, bb.bed_space_id, ab.student_id, ab.id, ab.bed_space_id,
                            'ly-do-CUA-B', 'INVITED', now(), now(), now()
                        FROM bookings bb, bookings ab WHERE bb.student_id = ? AND ab.id = ?""").params(b, bookingA).update();

        String file = call(token(a), "GET", "/me/privacy/export", null).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"du-lieu-cua-toi.json\""))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$['Yêu cầu đổi phòng'].length()").value(1))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(file).contains("SE170001", "se170001@fpt.edu.vn", "0123456789", "CHU TK A", "SLEEP", "dong-CUA-A", "ck-CUA-A",
                "bao-CUA-A", "tb-CUA-A").doesNotContain("SE170002", "9999999999", "CUA-B", "CHU TK B");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'PERSONAL_DATA_EXPORT' AND target_id = ?", String.valueOf(a))).isEqualTo(1);
    }
}
