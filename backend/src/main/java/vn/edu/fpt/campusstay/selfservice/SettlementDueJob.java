package vn.edu.fpt.campusstay.selfservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.jobs.InstantJob;
import vn.edu.fpt.campusstay.operations.StayService;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Slice 13 spec 6.4: a statement the student did not answer in time is settled, each booking in its own transaction. */
@Component
class SettlementDueJob implements InstantJob {

    private static final Logger log = LoggerFactory.getLogger(SettlementDueJob.class);

    // A disputed booking waits for the manager's decision (slice 14 spec 4.1), checked again under the lock below.
    private static final String DUE = """
            SELECT id FROM bookings b WHERE status = 'CHECKOUT_REVIEW' AND review_due_at <= ?
              AND NOT EXISTS (SELECT 1 FROM checkout_reviews r WHERE r.booking_id = b.id AND r.disputed_at IS NOT NULL)""";

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final StayService stays;
    private final CheckoutReviewService reviews;

    SettlementDueJob(JdbcClient jdbc, TransactionTemplate tx, StayService stays, CheckoutReviewService reviews) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.stays = stays;
        this.reviews = reviews;
    }

    @Override
    public String name() {
        return "SETTLEMENT_AUTO";
    }

    @Override
    public Optional<String> run(Instant now) {
        List<Long> ids = jdbc.sql(DUE + " ORDER BY id").param(Timestamp.from(now)).query(Long.class).list();
        int done = 0;
        for (long id : ids) {
            try {
                Boolean settled = tx.execute(s -> {
                    stays.lock(id);
                    // Checked again under the lock: the student may have accepted meanwhile.
                    if (jdbc.sql(DUE + " AND id = ?").params(Timestamp.from(now), id).query(Long.class).optional().isEmpty()) {
                        return false;
                    }
                    reviews.finalizeSettlement(id, "TIMEOUT");
                    return true;
                });
                done += Boolean.TRUE.equals(settled) ? 1 : 0;
            } catch (RuntimeException e) {
                log.error("Could not settle the check-out of booking {}", id, e);
            }
        }
        return done == 0 ? Optional.empty() : Optional.of(done + " lượt trả phòng được tự quyết toán");
    }
}
