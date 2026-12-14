package vn.edu.fpt.campusstay.operations;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.CsvCells;
import vn.edu.fpt.campusstay.payment.PaymentService;
import vn.edu.fpt.campusstay.refund.AccountMask;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Refunds not tied to one incoming transfer (spec slice 7 §9): room fee, deposit, room price difference. The
 * "Cần hoàn" queue merges them with the slice-4 transaction refunds.
 */
@Service
public class RefundService {

    /** {@code bookingId}: null for a deposit V20 returned before the student had any booking (lát 23). */
    public record RefundView(long id, long studentId, String studentCode, String fullName, Long bookingId, String kind,
                             BigDecimal amount, String reason, Instant createdAt, Instant refundedAt, String refundRef,
                             String refundNote) {}

    /** One line of "Cần hoàn": {@code source} TRANSACTION (id = payment transaction) or REFUND (id = refunds row). */
    public record QueueItem(String source, long id, String studentCode, String fullName, String kind, BigDecimal amount,
                            String reason, Instant createdAt, String bankBin, String accountNo, String holderName,
                            boolean missingAccount, boolean exported, BigDecimal refundDue, BigDecimal refundedAmount) {

        QueueItem masked() {
            return new QueueItem(source, id, studentCode, fullName, kind, amount, reason, createdAt, bankBin,
                    AccountMask.mask(accountNo), holderName, missingAccount, exported, refundDue, refundedAmount);
        }
    }

    private static final String SELECT = """
            SELECT f.id, f.student_id, s.student_code, s.full_name, f.booking_id, f.kind, f.amount, f.reason, f.created_at,
                   f.refunded_at, f.refund_ref, f.refund_note
            FROM refunds f JOIN students s ON s.id = f.student_id""";

    private final JdbcClient jdbc;
    private final AuditService audit;
    private final Clock clock;
    private final NotificationService notifications;

    public RefundService(JdbcClient jdbc, Clock clock, AuditService audit, NotificationService notifications) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
        this.notifications = notifications;
    }

    /** Records an amount owed back; nothing for zero. */
    void create(long studentId, long bookingId, String kind, BigDecimal amount, String reason) {
        if (amount.signum() <= 0) {
            return;
        }
        jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, ?, ?, ?, ?)""")
                .params(studentId, bookingId, kind, amount, reason, Timestamp.from(clock.instant())).update();
    }

    /** Slice 14 spec 6.1, 6.3: the account number in full only for the accountant, masked at the API for every other role. */
    @Transactional(readOnly = true)
    public List<QueueItem> queue(boolean missingAccountOnly) {
        List<QueueItem> items = jdbc.sql("""
                        SELECT q.*, ra.bank_bin, ra.account_no, ra.holder_name, ra.student_id IS NULL AS missing_account
                        FROM (SELECT 'TRANSACTION' AS source, t.id, s.id AS student_id, s.student_code, s.full_name,
                                     'TRANSFER' AS kind, t.refund_due - t.refunded_amount AS amount,
                                     coalesce(t.note, 'Tiền chuyển khoản cần hoàn') AS reason, t.created_at, FALSE AS exported,
                                     t.refund_due, t.refunded_amount
                              FROM payment_transactions t LEFT JOIN invoices i ON i.id = t.invoice_id
                              LEFT JOIN students s ON s.id = i.student_id
                              WHERE t.refund_due > t.refunded_amount
                              UNION ALL
                              SELECT 'REFUND', f.id, s.id, s.student_code, s.full_name, f.kind, f.amount, f.reason, f.created_at,
                                     f.exported_at IS NOT NULL, f.amount, 0
                              FROM refunds f JOIN students s ON s.id = f.student_id WHERE f.refunded_at IS NULL) q
                        LEFT JOIN refund_accounts ra ON ra.student_id = q.student_id
                        WHERE NOT :missing OR ra.student_id IS NULL
                        ORDER BY q.created_at, q.id""")
                .param("missing", missingAccountOnly).query(QueueItem.class).list();
        return CurrentUser.hasRole(Role.ACCOUNTANT) ? items : items.stream().map(QueueItem::masked).toList();
    }

    /** Spec 6.3: the transfer list for the bank, accountant only (the controller checks the role). */
    @Transactional // lát 23, lỗi 60: stamps refund lines with an account as exported, which locks the account until marked sent
    public byte[] queueCsv() {
        StringBuilder out = new StringBuilder("\uFEFF");
        out.append(CsvCells.row(List.of("Họ tên", "MSSV", "Số tiền", "Ngân hàng", "Số tài khoản", "Tên chủ tài khoản",
                "Nội dung chuyển khoản"))).append("\r\n");
        // Lát 26: a line the bank sent back stays out until the student saves the account after the bounce.
        List<Long> waiting = jdbc.sql("""
                        SELECT f.id FROM refunds f JOIN refund_accounts ra ON ra.student_id = f.student_id
                        WHERE f.refunded_at IS NULL AND f.bounced_at IS NOT NULL AND ra.updated_at <= f.bounced_at""")
                .query(Long.class).list();
        List<QueueItem> items = queue(false).stream()
                .filter(q -> !("REFUND".equals(q.source()) && waiting.contains(q.id()))).toList();
        Long[] exported = items.stream().filter(q -> "REFUND".equals(q.source()) && !q.missingAccount())
                .map(QueueItem::id).toArray(Long[]::new);
        jdbc.sql("UPDATE refunds SET exported_at = ? WHERE id = ANY(?)").params(Timestamp.from(clock.instant()), exported)
                .update();
        for (QueueItem q : items) {
            String content = q.studentCode() == null ? null
                    : ("DEPOSIT".equals(q.kind()) ? "HOAN COC " : "HOAN TIEN ") + q.studentCode();
            out.append(CsvCells.row(java.util.Arrays.asList(q.fullName(), q.studentCode(), q.amount().toPlainString(),
                    q.bankBin(), q.accountNo(), q.holderName(), content))).append("\r\n");
        }
        return out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public List<RefundView> forStudent(long studentId) {
        return jdbc.sql(SELECT + " WHERE f.student_id = ? ORDER BY f.id DESC").param(studentId).query(RefundView.class).list();
    }

    /** The accountant sent the money outside the system. No money moves here. */
    @Transactional
    public RefundView markRefunded(long id, LocalDate refundedOn, String reference, String note) {
        PaymentService.requireNotFuture(refundedOn, clock);
        boolean open = jdbc.sql("SELECT refunded_at IS NULL FROM refunds WHERE id = ? FOR UPDATE").param(id)
                .query(Boolean.class).optional().orElseThrow(BusinessException::notFound);
        if (!open) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOTHING_TO_REFUND", "Khoản này đã được hoàn");
        }
        jdbc.sql("UPDATE refunds SET refunded_at = ?, refund_ref = ?, refund_note = ?, refunded_by = ? WHERE id = ?")
                .params(Timestamp.from(refundedOn.atStartOfDay(ClockConfig.ZONE).toInstant()), reference.trim(),
                        note == null || note.isBlank() ? null : note.trim(), CurrentUser.id(), id)
                .update();
        audit.record("REFUND_MARKED", AuditTarget.refund(id), null,
                Map.of("refundedOn", refundedOn.toString(), "reference", reference.trim()), null);
        RefundView refund = jdbc.sql(SELECT + " WHERE f.id = ?").param(id).query(RefundView.class).single();
        notifications.refunded(refund.studentId(), refund.amount(), refundedOn);
        return refund;
    }

    /**
     * Lát 26 dòng 82: the bank sent an exported refund back (wrong account...). The line is no longer "exported", so the
     * student's account opens again and the next bank file carries it. No money moves here.
     */
    @Transactional
    public RefundView bounce(long id, String reason) {
        String why = reason.strip();
        if (why.length() < 10) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Lý do cần ít nhất 10 ký tự");
        }
        record Line(Instant exportedAt, Instant refundedAt) {}
        Line line = jdbc.sql("SELECT exported_at, refunded_at FROM refunds WHERE id = ? FOR UPDATE").param(id)
                .query(Line.class).optional().orElseThrow(BusinessException::notFound);
        if (line.refundedAt() != null || line.exportedAt() == null) {
            throw new BusinessException(HttpStatus.CONFLICT, "NOT_EXPORTED", "Khoản này không ở trạng thái đã xuất file mà chưa hoàn");
        }
        jdbc.sql("UPDATE refunds SET exported_at = NULL, bounced_at = ? WHERE id = ?").params(Timestamp.from(clock.instant()), id).update();
        audit.record("REFUND_BOUNCED", AuditTarget.refund(id), Map.of("exportedAt", line.exportedAt().toString()),
                java.util.Collections.singletonMap("exportedAt", null), why);
        RefundView refund = jdbc.sql(SELECT + " WHERE f.id = ?").param(id).query(RefundView.class).single();
        notifications.refundBounced(refund.studentId(), refund.amount());
        return refund;
    }
}
