package vn.edu.fpt.campusstay.refund;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Slice 14 spec 6.1: the account the accountant sends a student's refunds to. */
@Service
public class RefundAccountService {

    public record Account(String bankBin, String accountNo, String holderName, Instant updatedAt) {}

    public record AccountInput(@NotNull @Pattern(regexp = "\\d{6}") String bankBin,
                               @NotNull @Pattern(regexp = "\\d{6,20}") String accountNo,
                               @NotBlank @Size(max = 100) String holderName) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;

    public RefundAccountService(JdbcClient jdbc, Clock clock, AuditService audit) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Optional<Account> get(long studentId) {
        return jdbc.sql("SELECT bank_bin, account_no, holder_name, updated_at FROM refund_accounts WHERE student_id = ?")
                .param(studentId).query(Account.class).optional();
    }

    @Transactional
    public Account put(long studentId, AccountInput in) {
        jdbc.sql("SELECT id FROM students WHERE id = ? FOR UPDATE").param(studentId).query(Long.class).single();
        // Locked once the accountant sent one refund of a check-out and another of it still waits (spec 6.1).
        boolean halfSent = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM refunds o JOIN refunds d ON d.booking_id = o.booking_id
                                       WHERE o.student_id = ? AND o.refunded_at IS NULL AND d.refunded_at IS NOT NULL)""")
                .param(studentId).query(Boolean.class).single();
        if (halfSent) {
            throw new BusinessException(HttpStatus.CONFLICT, "REFUND_ACCOUNT_LOCKED",
                    "Kế toán đang chuyển tiền hoàn vào tài khoản cũ, chưa sửa được số tài khoản");
        }
        Map<String, Object> before = get(studentId).map(RefundAccountService::masked).orElse(null);
        jdbc.sql("""
                        INSERT INTO refund_accounts (student_id, bank_bin, account_no, holder_name, updated_at)
                        VALUES (?, ?, ?, ?, ?)
                        ON CONFLICT (student_id) DO UPDATE SET bank_bin = excluded.bank_bin, account_no = excluded.account_no,
                            holder_name = excluded.holder_name, updated_at = excluded.updated_at""")
                .params(studentId, in.bankBin(), in.accountNo(), in.holderName().trim(), Timestamp.from(clock.instant()))
                .update();
        Account saved = get(studentId).orElseThrow();
        audit.record("REFUND_ACCOUNT_UPDATE", AuditTarget.student(studentId), before, masked(saved), null);
        return saved;
    }

    /** What the audit log keeps: never the full number. */
    private static Map<String, Object> masked(Account a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bankBin", a.bankBin());
        m.put("accountNo", AccountMask.mask(a.accountNo()));
        m.put("holderName", a.holderName());
        return m;
    }
}
