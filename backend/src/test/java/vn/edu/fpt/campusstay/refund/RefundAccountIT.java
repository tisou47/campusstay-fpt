package vn.edu.fpt.campusstay.refund;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 14 spec 6.1, 6.3: the student's refund account, masked everywhere but for the accountant and the student. */
class RefundAccountIT extends OperationsTestBase {

    static final String ACCOUNT = "{\"bankBin\":\"970436\",\"accountNo\":\"0123456789\",\"holderName\":\"NGUYEN VAN A\"}";

    long a;
    long ba;

    @BeforeEach
    void student() {
        a = student("SE170001", Gender.MALE);
        ba = booking(a, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_OUT");
    }

    long refund(BigDecimal amount) {
        return jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, 'DEPOSIT', ?, 'Hoàn cọc', ?) RETURNING id""")
                .params(a, ba, amount, Timestamp.from(NOW)).query(Long.class).single();
    }

    void put(String body) throws Exception {
        call(token(a), "PUT", "/me/refund-account", body).andExpect(status().isOk());
    }

    @Test
    void studentSavesAndReadsFullNumber() throws Exception {
        call(token(a), "GET", "/me/refund-account", null).andExpect(status().isNoContent());
        put(ACCOUNT);
        call(token(a), "GET", "/me/refund-account", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNo").value("0123456789")).andExpect(jsonPath("$.holderName").value("NGUYEN VAN A"));
        put("{\"bankBin\":\"970436\",\"accountNo\":\"9876543210\",\"holderName\":\"NGUYEN VAN A\"}");
        assertThat(jdbc.sql("SELECT account_no FROM refund_accounts").query(String.class).single()).isEqualTo("9876543210");
    }

    // R5: TC-110
    @Test
    void invalidAccountsRejected() throws Exception {
        for (String body : List.of(
                "{\"bankBin\":\"970436\",\"accountNo\":\"12345\",\"holderName\":\"A\"}",
                "{\"bankBin\":\"970436\",\"accountNo\":\"123456789012345678901\",\"holderName\":\"A\"}",
                "{\"bankBin\":\"970436\",\"accountNo\":\"12345abc\",\"holderName\":\"A\"}",
                "{\"bankBin\":\"970436\",\"accountNo\":\"123456\",\"holderName\":\"   \"}",
                "{\"bankBin\":\"97043\",\"accountNo\":\"123456\",\"holderName\":\"A\"}")) {
            call(token(a), "PUT", "/me/refund-account", body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        put("{\"bankBin\":\"970436\",\"accountNo\":\"123456\",\"holderName\":\"A\"}");
        put("{\"bankBin\":\"970436\",\"accountNo\":\"12345678901234567890\",\"holderName\":\"A\"}");
    }

    void exportCsv() throws Exception {
        call(accountant, "GET", "/admin/refund-queue.csv", null).andExpect(status().isOk());
    }

    void locked() throws Exception {
        call(token(a), "PUT", "/me/refund-account", ACCOUNT).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_ACCOUNT_LOCKED"));
    }

    /** Lát 23, lỗi 60: locked once a refund went out in the bank file and is not yet marked sent. */
    @Test
    void lockedWhileExportedNotMarked() throws Exception {
        put(ACCOUNT);
        refund(new BigDecimal(200_000));
        exportCsv();
        locked();
    }

    @Test
    void unlockedAfterMarked() throws Exception {
        put(ACCOUNT);
        long r = refund(new BigDecimal(200_000));
        exportCsv();
        call(accountant, "POST", "/admin/refunds/" + r + "/refund", "{\"refundedOn\":\"2026-12-09\",\"reference\":\"UNC-1\"}")
                .andExpect(status().isOk());
        put(ACCOUNT);
    }

    org.springframework.test.web.servlet.ResultActions bounce(String token, long id, String reason) throws Exception {
        return call(token, "POST", "/admin/refunds/" + id + "/bounce", "{\"reason\":\"" + reason + "\"}");
    }

    /** Lát 26 dòng 82: the bank sent an exported refund back; the account opens again for the student to fix. */
    // R5: TC-107
    @Test
    void bouncedRefund_unlocksAccount() throws Exception {
        put(ACCOUNT);
        long r = refund(new BigDecimal(300_000));
        exportCsv();
        call(accountant, "GET", "/admin/refund-queue", null)
                .andExpect(jsonPath("$[?(@.source == 'REFUND' && @.id == " + r + ")].exported").value(org.hamcrest.Matchers.contains(true)));
        locked();

        bounce(accountant, r, "Sai số tài khoản người nhận").andExpect(status().isOk());
        call(accountant, "GET", "/admin/refund-queue", null)
                .andExpect(jsonPath("$[?(@.source == 'REFUND' && @.id == " + r + ")].exported").value(org.hamcrest.Matchers.contains(false)));
        put(ACCOUNT);
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'REFUND_BOUNCED' AND target_id = ?").param(String.valueOf(r))
                .query(String.class).list()).containsExactly("Sai số tài khoản người nhận");
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ? AND title = 'Chuyển tiền hoàn không thành công'")
                .param(a).query(String.class).single()).contains("300.000");
    }

    /** Review finding: the next bank file skips a bounced refund until the student saves the account again. */
    @Test
    void bouncedRefund_leftOutOfNextCsvUntilAccountSaved() throws Exception {
        put(ACCOUNT);
        long r = refund(new BigDecimal(300_000));
        exportCsv();
        bounce(accountant, r, "Sai số tài khoản người nhận").andExpect(status().isOk());
        clock.set(NOW.plusSeconds(60));
        String csv = call(accountant, "GET", "/admin/refund-queue.csv", null).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).doesNotContain("HOAN COC SE170001");
        put(ACCOUNT); // not locked: the line was not stamped again
        clock.set(NOW.plusSeconds(120));
        csv = call(accountant, "GET", "/admin/refund-queue.csv", null).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).contains("HOAN COC SE170001");
        locked();
    }

    // R5: TC-111
    @Test
    void bounceTwice_orRefunded_returns409_andChangesNothing() throws Exception {
        put(ACCOUNT);
        long r = refund(new BigDecimal(300_000));
        exportCsv();
        bounce(accountant, r, "Sai số tài khoản người nhận").andExpect(status().isOk());
        bounce(accountant, r, "Sai số tài khoản người nhận").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_EXPORTED"));
        exportCsv();
        call(accountant, "POST", "/admin/refunds/" + r + "/refund", "{\"refundedOn\":\"2026-12-09\",\"reference\":\"UNC-1\"}")
                .andExpect(status().isOk());
        bounce(manager, r, "Sai số tài khoản người nhận").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_EXPORTED"));
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'REFUND_BOUNCED'").query(Long.class).single()).isEqualTo(1);
    }

    // R5: TC-112
    @Test
    void bounceShortReason_returns400_staff403_unknown404() throws Exception {
        put(ACCOUNT);
        long r = refund(new BigDecimal(300_000));
        exportCsv();
        bounce(accountant, r, "  sai   ").andExpect(status().isBadRequest());
        bounce(staff, r, "Sai số tài khoản người nhận").andExpect(status().isForbidden());
        bounce(accountant, 999_999, "Sai số tài khoản người nhận").andExpect(status().isNotFound());
        locked();
    }

    @Test
    void notLockedBeforeExport() throws Exception {
        put(ACCOUNT);
        refund(new BigDecimal(200_000));
        put(ACCOUNT);
    }

    /** No longer per check-out: a line exported for booking A still locks while booking B is settled. */
    @Test
    void lockAcrossBookings() throws Exception {
        put(ACCOUNT);
        refund(new BigDecimal(200_000));
        exportCsv();
        long bb = booking(a, bed(room(r4, "102", Gender.MALE), "B1"), spring, "CHECKED_OUT");
        jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, 'ROOM_FEE', 100000, 'Hoàn tiền phòng', ?)""")
                .params(a, bb, Timestamp.from(NOW)).update();
        locked();
    }

    /** A line exported with no account could not be sent: the student must still be able to add one. */
    @Test
    void exportedWithoutAccount_notLocked() throws Exception {
        refund(new BigDecimal(200_000));
        exportCsv();
        put(ACCOUNT);
    }

    @Test
    void queueMasksForEveryRoleButTheAccountant() throws Exception {
        put(ACCOUNT);
        refund(new BigDecimal(200_000));
        call(accountant, "GET", "/admin/refund-queue", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].accountNo").value("0123456789")).andExpect(jsonPath("$[0].missingAccount").value(false));
        for (String token : List.of(manager, staff, bearer(Role.SUPER_ADMIN))) {
            call(token, "GET", "/admin/refund-queue", null).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].accountNo").value("••••6789"));
        }
        call(accountant, "GET", "/admin/refund-queue.csv", null).andExpect(status().isOk());
        call(manager, "GET", "/admin/refund-queue.csv", null).andExpect(status().isForbidden());
        // Review focus 5: the full number is nowhere in the audit log or the notifications.
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'REFUND_ACCOUNT_UPDATE'").query(Long.class).single())
                .isEqualTo(1);
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM audit_log WHERE coalesce(before_state::text, '') || coalesce(after_state::text, '')
                            || coalesce(reason, '') LIKE '%0123456789%'""").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM notifications WHERE body LIKE '%0123456789%'").query(Long.class).single()).isZero();
    }

    @Test
    void queueFiltersMissingAccount() throws Exception {
        refund(new BigDecimal(200_000));
        call(accountant, "GET", "/admin/refund-queue?missingAccount=true", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].missingAccount").value(true));
        put(ACCOUNT);
        call(accountant, "GET", "/admin/refund-queue?missingAccount=true", null).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void csvHasTheTransferLines() throws Exception {
        put("{\"bankBin\":\"970436\",\"accountNo\":\"0123456789\",\"holderName\":\"=HYPERLINK(1)\"}");
        refund(new BigDecimal(200_000));
        String csv = call(accountant, "GET", "/admin/refund-queue.csv", null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String[] lines = csv.split("\r?\n");
        assertThat(lines[0]).contains("Họ tên", "MSSV", "Số tiền", "Ngân hàng", "Số tài khoản", "Tên chủ tài khoản", "Nội dung");
        assertThat(lines[1]).contains("SE170001", "200000", "970436", "0123456789", "'=HYPERLINK(1)", "HOAN COC SE170001");
    }
}
