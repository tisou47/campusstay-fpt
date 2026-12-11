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

    /** Locked once the accountant sent one refund of a check-out while another of it still waits; open again after. */
    @Test
    void lockedWhileARefundIsHalfSent() throws Exception {
        put(ACCOUNT);
        long first = refund(new BigDecimal(200_000));
        long second = jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, 'ROOM_FEE', 100000, 'Hoàn tiền phòng', ?) RETURNING id""")
                .params(a, ba, Timestamp.from(NOW)).query(Long.class).single();
        put(ACCOUNT); // nothing sent yet
        call(accountant, "POST", "/admin/refunds/" + first + "/refund", "{\"refundedOn\":\"2026-12-09\",\"reference\":\"UNC-1\"}")
                .andExpect(status().isOk());
        call(token(a), "PUT", "/me/refund-account", ACCOUNT).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_ACCOUNT_LOCKED"));
        call(accountant, "POST", "/admin/refunds/" + second + "/refund", "{\"refundedOn\":\"2026-12-09\",\"reference\":\"UNC-2\"}")
                .andExpect(status().isOk());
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
