package vn.edu.fpt.campusstay.privacy;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.jobs.DailyJob;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.time.LocalDate;
import java.util.List;

/** Deletes a refund account REFUND_ACCOUNT_KEEP_DAYS after its last use or edit, once nothing can be sent to it (spec 5.4). */
@Component
public class RefundAccountPurgeJob implements DailyJob {

    private final JdbcClient jdbc;
    private final SettingsService settings;
    private final AuditService audit;

    RefundAccountPurgeJob(JdbcClient jdbc, SettingsService settings, AuditService audit) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.audit = audit;
    }

    @Override
    public String name() {
        return "REFUND_ACCOUNT_PURGE";
    }

    @Override
    public List<String> run(LocalDate day) {
        int keep = settings.getInt(SettingKey.REFUND_ACCOUNT_KEEP_DAYS);
        List<Long> purged = jdbc.sql("""
                        DELETE FROM refund_accounts ra
                        WHERE (greatest(ra.updated_at,
                                        (SELECT max(r.refunded_at) FROM refunds r WHERE r.student_id = ra.student_id),
                                        (SELECT max(t.refunded_at) FROM payment_transactions t JOIN invoices i ON i.id = t.invoice_id
                                         WHERE i.student_id = ra.student_id)) AT TIME ZONE 'Asia/Ho_Chi_Minh')::date < :before
                          AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.student_id = ra.student_id
                                          AND b.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                              ))
                          AND NOT EXISTS (SELECT 1 FROM refunds r WHERE r.student_id = ra.student_id AND r.refunded_at IS NULL)
                          AND NOT EXISTS (SELECT 1 FROM payment_transactions t JOIN invoices i ON i.id = t.invoice_id
                                          WHERE i.student_id = ra.student_id AND t.refund_due > t.refunded_amount)
                        RETURNING student_id""")
                .param("before", day.minusDays(keep)).query(Long.class).list();
        purged.forEach(id -> audit.record("REFUND_ACCOUNT_PURGE", AuditTarget.student(id), null, null, null));
        return purged.isEmpty() ? List.of() : List.of("Xóa " + purged.size() + " số tài khoản nhận hoàn quá hạn giữ");
    }
}
