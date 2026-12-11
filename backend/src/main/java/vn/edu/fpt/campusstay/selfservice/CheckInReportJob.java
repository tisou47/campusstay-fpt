package vn.edu.fpt.campusstay.selfservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.jobs.InstantJob;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Slice 13 spec 5.3: a check-in record not sent in time is closed as "every item OK", each booking in its own transaction. */
@Component
class CheckInReportJob implements InstantJob {

    private static final Logger log = LoggerFactory.getLogger(CheckInReportJob.class);

    private static final String DUE = """
            SELECT id FROM bookings b WHERE status IN ('CHECKED_IN', 'OVERSTAY') AND checkin_report_due_at <= ?
              AND NOT EXISTS (SELECT 1 FROM inspection_records r WHERE r.booking_id = b.id AND r.kind = 'CHECK_IN')""";

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final StayService stays;
    private final InspectionService inspections;
    private final SettingsService settings;

    CheckInReportJob(JdbcClient jdbc, TransactionTemplate tx, StayService stays, InspectionService inspections,
                     SettingsService settings) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.stays = stays;
        this.inspections = inspections;
        this.settings = settings;
    }

    @Override
    public String name() {
        return "CHECKIN_REPORT_AUTO";
    }

    @Override
    public Optional<String> run(Instant now) {
        List<Long> ids = jdbc.sql(DUE + " ORDER BY id").param(Timestamp.from(now)).query(Long.class).list();
        int done = 0;
        for (long id : ids) {
            try {
                Boolean closed = tx.execute(s -> {
                    stays.lock(id);
                    // Checked again under the lock: the student may have sent it meanwhile.
                    if (jdbc.sql(DUE + " AND id = ?").params(Timestamp.from(now), id).query(Long.class).optional().isEmpty()) {
                        return false;
                    }
                    inspections.autoAcceptCheckIn(id, settings.getInt(SettingKey.CHECKIN_REPORT_HOURS));
                    return true;
                });
                done += Boolean.TRUE.equals(closed) ? 1 : 0;
            } catch (RuntimeException e) {
                log.error("Could not auto-accept the check-in record of booking {}", id, e);
            }
        }
        return done == 0 ? Optional.empty() : Optional.of(done + " biên bản nhận phòng được tự chốt");
    }
}
