package vn.edu.fpt.campusstay.operations;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;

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

    public record RefundView(long id, long studentId, String studentCode, String fullName, long bookingId, String kind,
                             BigDecimal amount, String reason, Instant createdAt, Instant refundedAt, String refundRef,
                             String refundNote) {}

    /** One line of "Cần hoàn": {@code source} TRANSACTION (id = payment transaction) or REFUND (id = refunds row). */
    public record QueueItem(String source, long id, String studentCode, String fullName, String kind, BigDecimal amount,
                            String reason, Instant createdAt) {}

    private static final String SELECT = """
            SELECT f.id, f.student_id, s.student_code, s.full_name, f.booking_id, f.kind, f.amount, f.reason, f.created_at,
                   f.refunded_at, f.refund_ref, f.refund_note
            FROM refunds f JOIN students s ON s.id = f.student_id""";

    private final JdbcClient jdbc;
    private final AuditService audit;
    private final Clock clock;

    public RefundService(JdbcClient jdbc, Clock clock, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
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

    @Transactional(readOnly = true)
    public List<QueueItem> queue() {
        return jdbc.sql("""
                        SELECT 'TRANSACTION' AS source, t.id, s.student_code, s.full_name, 'TRANSFER' AS kind,
                               t.refund_due - t.refunded_amount AS amount, coalesce(t.note, 'Tiền chuyển khoản cần hoàn') AS reason, t.created_at
                        FROM payment_transactions t LEFT JOIN invoices i ON i.id = t.invoice_id
                        LEFT JOIN students s ON s.id = i.student_id
                        WHERE t.refund_due > t.refunded_amount
                        UNION ALL
                        SELECT 'REFUND', f.id, s.student_code, s.full_name, f.kind, f.amount, f.reason, f.created_at
                        FROM refunds f JOIN students s ON s.id = f.student_id WHERE f.refunded_at IS NULL
                        ORDER BY created_at, id""")
                .query(QueueItem.class).list();
    }

    @Transactional(readOnly = true)
    public List<RefundView> forStudent(long studentId) {
        return jdbc.sql(SELECT + " WHERE f.student_id = ? ORDER BY f.id DESC").param(studentId).query(RefundView.class).list();
    }

    /** The accountant sent the money outside the system. No money moves here. */
    @Transactional
    public RefundView markRefunded(long id, LocalDate refundedOn, String reference, String note) {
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
        return jdbc.sql(SELECT + " WHERE f.id = ?").param(id).query(RefundView.class).single();
    }
}
