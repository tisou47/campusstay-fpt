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
