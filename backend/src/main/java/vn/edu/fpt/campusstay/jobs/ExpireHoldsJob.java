package vn.edu.fpt.campusstay.jobs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.registration.RegistrationService;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Spec slice 5 §5.1: every PENDING_PAYMENT past its hold, each in its own transaction; one failure skips only it. */
@Component
class ExpireHoldsJob implements InstantJob {

    private static final Logger log = LoggerFactory.getLogger(ExpireHoldsJob.class);

    private final JdbcClient jdbc;
    private final RegistrationService registration;

    ExpireHoldsJob(JdbcClient jdbc, RegistrationService registration) {
        this.jdbc = jdbc;
        this.registration = registration;
    }

    @Override
    public String name() {
        return "HOLD_EXPIRY";
    }

    @Override
    public Optional<String> run(Instant now) {
        // Lát 23: V20 dropped the deposit line, so an invoice can be PAID while its application still waits. Settle it as
        // a payment would (renewal bed, late restore) before the expiry below refunds it.
        record Paid(long id, boolean live) {}
        List<Paid> paid = jdbc.sql("""
                        SELECT a.id, a.hold_expires_at > ? AS live FROM room_applications a
                        JOIN invoices i ON i.application_id = a.id AND i.kind = 'REGISTRATION'
                        WHERE a.status = 'PENDING_PAYMENT' AND i.status = 'PAID' ORDER BY a.id""")
                .param(Timestamp.from(now)).query(Paid.class).list();
        for (Paid p : paid) {
            try {
                if (p.live()) {
                    registration.markPaid(p.id());
                } else {
                    registration.settleLate(p.id());
                }
            } catch (RuntimeException e) {
                log.error("Could not settle paid application {}", p.id(), e);
            }
        }
        List<Long> ids = jdbc.sql("""
                        SELECT id FROM room_applications WHERE status = 'PENDING_PAYMENT' AND hold_expires_at <= ? ORDER BY id""")
                .param(Timestamp.from(now)).query(Long.class).list();
        int expired = 0;
        int cancelled = 0;
        int failed = 0;
        for (long id : ids) {
            try {
                RegistrationService.ExpireResult r = registration.expireLapsed(id);
                expired += r.expired() ? 1 : 0;
                cancelled += r.invoiceCancelled() ? 1 : 0;
            } catch (RuntimeException e) {
                failed++;
                log.error("Could not expire application {}", id, e);
            }
        }
        if (expired == 0 && failed == 0) {
            return Optional.empty();
        }
        return Optional.of(expired + " đơn hết hạn, " + cancelled + " hóa đơn bị hủy"
                + (failed == 0 ? "" : ", " + failed + " đơn lỗi sẽ thử lại"));
    }
}
