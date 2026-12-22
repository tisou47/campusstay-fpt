package vn.edu.fpt.campusstay.privacy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.audit.AuditCheckService;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 2026-12-23 quyen-rieng-tu 5.3: asking for erasure, what blocks it, and what approving it changes. */
class ErasureIT extends OperationsTestBase {

    static final String ACCOUNT = "{\"bankBin\":\"970436\",\"accountNo\":\"0123456789\",\"holderName\":\"CHU TK\"}";

    @Autowired AuditCheckService auditChecks;

    long a;
    long room;
    long left;

    @BeforeEach
    void students() {
        a = student("SE170001", Gender.MALE);
        room = room(r4, "101", Gender.MALE);
        left = booking(a, bed(room, "B1"), fall, "CHECKED_OUT");
    }

    ResultActions ask(long student) throws Exception {
        return call(token(student), "POST", "/me/privacy/erasure", "{\"reason\":\"  Tôi đã ra trường \"}");
    }

    long asked(long student) throws Exception {
        ask(student).andExpect(status().isCreated());
        return jdbc.sql("SELECT max(id) FROM erasure_requests").query(Long.class).single();
    }

    ResultActions approve(long id) throws Exception {
        return call(manager, "POST", "/admin/erasure-requests/" + id + "/approve", "{}");
    }

    long invoice(String status) {
        return jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, status, created_at)
                        VALUES (?, ?, 'DAMAGE', 100000, ?, now()) RETURNING id""").params(a, fall, status).query(Long.class).single();
    }

    @Test
    void everythingUnfinished_blocks_withItsReason() throws Exception {
        long paid = invoice("PAID");
        long lapsed = invoice("CANCELLED");
        Map<String, String> blockers = new LinkedHashMap<>();
        for (String s : List.of("ASSIGNED", "CHECKED_IN", "OVERSTAY", "CHECKOUT_PENDING", "CHECKOUT_REVIEW")) {
            blockers.put("UPDATE bookings SET status = '" + s + "' WHERE id = " + left, "UPDATE bookings SET status = 'CHECKED_OUT'");
        }
        for (String s : List.of("PENDING_PAYMENT", "PAID_WAITING_ALLOCATION")) {
            blockers.put("INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at) VALUES ("
                    + a + ", " + spring + ", " + r4 + ", 'MALE', 'NEW', '" + s + "', now(), now())", "DELETE FROM room_applications");
        }
        blockers.put("UPDATE invoices SET status = 'UNPAID' WHERE id = " + paid, "UPDATE invoices SET status = 'PAID' WHERE id = " + paid);
        blockers.put("UPDATE invoices SET status = 'PARTIALLY_PAID' WHERE id = " + paid + " ", "UPDATE invoices SET status = 'PAID' WHERE id = " + paid);
        blockers.put("INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at) VALUES (" + a + ", " + left
                + ", 'ROOM_FEE', 1000, 'x', now())", "DELETE FROM refunds");
        blockers.put("INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, invoice_id, result, refund_due, created_at) "
                + "VALUES ('SEPAY', 'x', 1000, '', now(), " + paid + ", 'OVERPAID', 1000, now())", "DELETE FROM payment_transactions");
        blockers.put("INSERT INTO payment_reports (invoice_id, student_id, amount, transferred_on, created_at) VALUES (" + lapsed + ", " + a
                + ", 1000, '2026-12-09', now())", "DELETE FROM payment_reports");
        blockers.put("INSERT INTO settlement_disputes (review_booking_id, booking_id, student_id, reason, created_at) VALUES (" + left + ", " + left
                + ", " + a + ", 'x', now())", "DELETE FROM settlement_disputes");
        blockers.put("WITH c AS (INSERT INTO damage_charges (booking_id, room_id, item_code, item_name, scope, total_amount, status, created_at) VALUES ("
                + left + ", " + room + ", 'SINK', 'Lavabo', 'SHARED', 1000, 'DISPUTED', now()) RETURNING id) INSERT INTO damage_charge_shares "
                + "(charge_id, student_id, booking_id, amount) SELECT id, " + a + ", " + left + ", 1000 FROM c", "TRUNCATE damage_charges CASCADE");
        // Lived in a term whose electricity and water is not billed yet: an invoice may still come.
        blockers.put("UPDATE bookings SET check_in_date = '2026-09-07' WHERE id = " + left, "UPDATE bookings SET check_in_date = NULL");

        for (var b : blockers.entrySet()) {
            jdbc.sql(b.getKey()).update();
            ask(a).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ERASURE_BLOCKED"))
                    .andExpect(jsonPath("$.details.reasons", hasSize(1)));
            call(token(a), "GET", "/me/privacy", null).andExpect(jsonPath("$.blockers", hasSize(1)));
            jdbc.sql(b.getValue()).update();
        }
        // Never moves on by itself: what it still owes the student is their refund, checked above.
        jdbc.sql("INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at) "
                + "VALUES (?, ?, ?, 'MALE', 'NEW', 'LATE_PAYMENT_HOLD', now(), now())").params(a, spring, r4).update();
        // A short term that owns no month never gets an electricity and water run.
        long tiny = term("SUMMER", 2026, "CLOSED", "2026-09-01", "2026-09-05");
        jdbc.sql("UPDATE bookings SET check_in_date = '2026-09-01', term_id = ? WHERE id = ?").params(tiny, left).update();
        // The web and the app read the answer: an empty 201 looked like a lost connection.
        ask(a).andExpect(status().isCreated()).andExpect(jsonPath("$.erasure.status").value("PENDING"));
        call(token(a), "GET", "/me/privacy", null).andExpect(jsonPath("$.erasure.status").value("PENDING"))
                .andExpect(jsonPath("$.erasure.reason").value("Tôi đã ra trường")).andExpect(jsonPath("$.blockers", empty()));
        ask(a).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ERASURE_PENDING"));
    }

    @Test
    void onlyTheManagerDecides_rejectNeedsAReason_andTheStudentMayAskAgain() throws Exception {
        long id = asked(a);
        for (String who : List.of(staff, accountant, bearer(Role.SUPER_ADMIN), token(a))) {
            call(who, "GET", "/admin/erasure-requests?status=PENDING", null).andExpect(status().isForbidden());
            call(who, "POST", "/admin/erasure-requests/" + id + "/approve", "{}").andExpect(status().isForbidden());
        }
        List<Integer> todo = read(call(manager, "GET", "/dashboard/todo", null), "$[?(@.key == 'ERASURE_REQUEST')].count");
        assertThat(todo).containsExactly(1);
        call(manager, "GET", "/admin/erasure-requests?status=PENDING", null).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].studentCode").value("SE170001")).andExpect(jsonPath("$[0].blockers", empty()));

        call(manager, "POST", "/admin/erasure-requests/" + id + "/reject", "{\"note\":\"  ngắn  \"}").andExpect(status().isBadRequest());
        call(manager, "POST", "/admin/erasure-requests/" + id + "/reject", "{\"note\":\"Trường còn cần đối chiếu hồ sơ\"}").andExpect(status().isNoContent());
        approve(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_DECIDED"));
        call(token(a), "GET", "/me/privacy", null).andExpect(jsonPath("$.erasure.status").value("REJECTED"))
                .andExpect(jsonPath("$.erasure.note").value("Trường còn cần đối chiếu hồ sơ"));
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND body LIKE '%đối chiếu hồ sơ%'", a)).isEqualTo(1);
        ask(a).andExpect(status().isCreated());
        call(manager, "GET", "/admin/erasure-requests?status=DECIDED", null).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].decidedBy").isNotEmpty());
    }

    @Test
    void approve_anonymises_andKeepsTheBooks() throws Exception {
        call(token(a), "PUT", "/me/refund-account", ACCOUNT).andExpect(status().isOk());
        call(token(a), "POST", "/me/privacy/notice", "{\"version\":\"2026-12-2\"}").andExpect(status().isNoContent());
        jdbc.sql("UPDATE students SET lifestyle = '{\"SLEEP\": 4}', lifestyle_updated_at = now() WHERE id = ?").param(a).update();
        jdbc.sql("INSERT INTO device_tokens (token, student_id) VALUES ('phone', ?)").param(a).update();
        jdbc.sql("INSERT INTO otp_codes (user_id, code_hash, expires_at, created_at) SELECT id, 'x', now(), now() FROM users WHERE student_id = ?").param(a).update();
        jdbc.sql("""
                        INSERT INTO allocation_batches (term_id, options, status, snapshot_hash, result, created_by, created_at)
                        VALUES (?, '{}', 'COMMITTED', 'x', CAST(? AS jsonb), (SELECT min(id) FROM users), now())""")
                .params(fall, """
                        {"clusters":[{"roomTypeId":1,"students":{"9999":{"fullName":"Người khác"}}},{"roomTypeId":2,"students":{"%d":
                        {"studentCode":"SE170001","fullName":"Sinh viên SE170001"},"9998":{"fullName":"Người khác"}}}]}""".formatted(a)).update();
        long friend = student("SE170009", Gender.MALE);
        jdbc.sql("INSERT INTO notifications (student_id, title, body, created_at) VALUES (?, 'Lời mời hoán đổi giường DP-1', "
                + "'Sinh viên SE170001 (SE170001) muốn hoán đổi giường với bạn.', now())").param(friend).update();
        long paid = invoice("PAID");
        String old = token(a);
        long id = asked(a);

        // Something new since the request: refused, nothing changed.
        jdbc.sql("UPDATE invoices SET status = 'UNPAID' WHERE id = ?").param(paid).update();
        approve(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ERASURE_BLOCKED"))
                .andExpect(jsonPath("$.details.reasons", hasSize(1)));
        jdbc.sql("UPDATE invoices SET status = 'PAID' WHERE id = ?").param(paid).update();
        approve(id).andExpect(status().isNoContent());

        Map<String, Object> s = jdbc.sql("SELECT * FROM students WHERE id = ?").param(a).query().singleRow();
        assertThat(s).containsEntry("full_name", "Sinh viên đã xóa dữ liệu").containsEntry("email", "xoa-" + a + "@xoa.invalid")
                .containsEntry("lifestyle", null).containsEntry("lifestyle_updated_at", null)
                .containsEntry("student_code", "SE170001").containsEntry("cohort", "K18").containsEntry("major", "SE");
        for (String table : List.of("refund_accounts", "device_tokens", "notifications", "privacy_notice_reads")) {
            assertThat(count("SELECT count(*) FROM " + table + " WHERE student_id = ?", a)).as(table).isZero();
        }
        assertThat(count("SELECT count(*) FROM otp_codes o JOIN users u ON u.id = o.user_id WHERE u.student_id = ?", a)).isZero();
        assertThat(count("SELECT count(*) FROM invoices WHERE student_id = ?", a)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM bookings WHERE student_id = ?", a)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM users WHERE student_id = ? AND NOT enabled AND email LIKE 'xoa-%'", a)).isEqualTo(1);

        String batch = jdbc.sql("SELECT result::text FROM allocation_batches").query(String.class).single();
        assertThat(batch).doesNotContain("Sinh viên SE170001").contains("Sinh viên đã xóa dữ liệu", "\"studentCode\": \"SE170001\"");
        assertThat(batch.split("Người khác", -1)).hasSize(3);
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ?").param(friend).query(String.class).single())
                .isEqualTo("Sinh viên đã xóa dữ liệu (SE170001) muốn hoán đổi giường với bạn.");

        call(old, "GET", "/me/profile", null).andExpect(status().isUnauthorized());
        call(null, "POST", "/auth/otp/request", "{\"studentCode\":\"SE170001\"}");
        assertThat(count("SELECT count(*) FROM otp_codes")).isZero();
        assertThat(auditChecks.run(null).passed()).isTrue();
        assertThat(count("SELECT count(*) FROM audit_log WHERE coalesce(before_state::text, '') || coalesce(after_state::text, '') || coalesce(reason, '') "
                + "SIMILAR TO '%(Sinh viên SE170001|se170001@|CHU TK)%'")).isZero();
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'PERSONAL_DATA_ERASE' AND target_id = ?", String.valueOf(a))).isEqualTo(1);
        call(manager, "GET", "/admin/students/" + a, null).andExpect(jsonPath("$.erased").value(true));
        approve(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_DECIDED"));
    }

    @Test
    void afterErasure_nothingWritesThePersonBack() throws Exception {
        approve(asked(a)).andExpect(status().isNoContent());
        call(manager, "PUT", "/admin/students/" + a, """
                {"fullName":"Tên Cũ","email":"se170001@fpt.edu.vn","gender":"MALE","academicStatus":"ACTIVE"}""")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_ERASED"));
        call(manager, "DELETE", "/admin/students/" + a, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));

        String csv = "MSSV,Họ tên,Email,Giới tính,Khóa,Ngành,Trạng thái\nSE170001,Tên Cũ,se170001@fpt.edu.vn,Nam,K17,SE,Đang học\n";
        for (String dry : List.of("true", "false")) {
            mvc.perform(multipart(API + "/admin/students/import").file(new MockMultipartFile("file", "ds.csv", "text/csv",
                            csv.getBytes(StandardCharsets.UTF_8))).param("dryRun", dry).header("Authorization", manager))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.updated").value(0)).andExpect(jsonPath("$.errors", hasSize(1)))
                    .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.containsString("xóa dữ liệu")));
        }
        assertThat(count("SELECT count(*) FROM students WHERE id = ? AND full_name = 'Sinh viên đã xóa dữ liệu'", a)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM users WHERE student_id = ? AND enabled", a)).isZero();
    }

    /** Requests let in just before the erasure: they either finish first (and block it) or change nothing. */
    @Test
    void writesAtTheSameMomentAsTheErasure_neverLeaveDataBehind() throws Exception {
        for (int n = 0; n < 8; n++) {
            long s = student("SE18%04d".formatted(n), Gender.MALE);
            jdbc.sql("UPDATE students SET lifestyle = '{}', lifestyle_updated_at = now() WHERE id = ?").param(s).update();
            jdbc.sql("UPDATE academic_terms SET registration_open_at = '2026-12-01', registration_close_at = '2026-12-20' WHERE id = ?").param(spring).update();
            long id = asked(s);
            String token = token(s);
            String csv = "MSSV,Họ tên,Email,Giới tính,Khóa,Ngành,Trạng thái\nSE18%04d,Tên Mới,moi%d@fpt.edu.vn,Nam,K18,SE,Đang học\n".formatted(n, n);
            List<Integer> out = together(List.of(
                    () -> approve(id).andReturn().getResponse().getStatus(),
                    () -> call(token, "PUT", "/me/refund-account", ACCOUNT).andReturn().getResponse().getStatus(),
                    () -> call(token, "POST", "/me/applications", "{\"type\":\"NEW\",\"roomTypeId\":" + r4 + "}").andReturn().getResponse().getStatus(),
                    () -> mvc.perform(multipart(API + "/admin/students/import").file(new MockMultipartFile("file", "ds.csv", "text/csv",
                            csv.getBytes(StandardCharsets.UTF_8))).param("dryRun", "false").header("Authorization", manager)).andReturn().getResponse().getStatus()));
            assertThat(out).allMatch(status -> status < 500);
            if (out.getFirst() == 204) {
                assertThat(count("SELECT count(*) FROM students WHERE id = ? AND full_name = 'Sinh viên đã xóa dữ liệu' AND email LIKE 'xoa-%'", s)).isEqualTo(1);
                assertThat(count("SELECT count(*) FROM users WHERE student_id = ? AND NOT enabled", s)).isEqualTo(1);
                assertThat(count("SELECT count(*) FROM refund_accounts WHERE student_id = ?", s)).isZero();
                assertThat(count("SELECT count(*) FROM room_applications WHERE student_id = ?", s)).isZero();
            } else {
                assertThat(out.getFirst()).isEqualTo(409);
                assertThat(count("SELECT count(*) FROM room_applications WHERE student_id = ?", s)).isEqualTo(1);
            }
        }
    }

    static List<Integer> together(List<Callable<Integer>> work) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(work.size())) {
            CyclicBarrier start = new CyclicBarrier(work.size());
            List<Future<Integer>> running = new ArrayList<>();
            for (Callable<Integer> w : work) {
                running.add(pool.submit(() -> {
                    start.await();
                    return w.call();
                }));
            }
            List<Integer> out = new ArrayList<>();
            for (Future<Integer> f : running) {
                out.add(f.get(30, TimeUnit.SECONDS));
            }
            return out;
        }
    }
}
