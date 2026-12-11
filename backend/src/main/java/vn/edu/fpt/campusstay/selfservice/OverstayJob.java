package vn.edu.fpt.campusstay.selfservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.jobs.InstantJob;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Slice 14 spec 5.1, plan ruling 12: a CHECKED_IN booking past 00:00 of (term end + 1) plus OVERSTAY_GRACE_HOURS, not
 * renewing on the same bed, becomes OVERSTAY; every day it stays so the student is reminded once and staff get one open
 * contact task. An instant job (not daily) so the grace ends at the right minute whatever the grace hours.
 */
@Component
class OverstayJob implements InstantJob {

    private static final Logger log = LoggerFactory.getLogger(OverstayJob.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final String DUE = """
            SELECT bk.id FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id
            WHERE bk.status = 'CHECKED_IN'
              AND (CAST(t.end_date + 1 AS timestamp) AT TIME ZONE 'Asia/Ho_Chi_Minh') + make_interval(hours => :grace) <= :now
              AND NOT EXISTS (SELECT 1 FROM bookings nb WHERE nb.previous_booking_id = bk.id AND nb.status = 'ASSIGNED'
                              AND nb.bed_space_id = bk.bed_space_id)""";

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final StayService stays;
    private final SettingsService settings;
    private final StaffTaskService tasks;
    private final NotificationService notifications;
    private final AuditService audit;

    OverstayJob(JdbcClient jdbc, TransactionTemplate tx, StayService stays, SettingsService settings, StaffTaskService tasks,
                NotificationService notifications, AuditService audit) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.stays = stays;
        this.settings = settings;
        this.tasks = tasks;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Override
    public String name() {
        return "OVERSTAY";
    }

    @Override
    public Optional<String> run(Instant now) {
        int grace = settings.getInt(SettingKey.OVERSTAY_GRACE_HOURS);
        List<Long> due = jdbc.sql(DUE + " ORDER BY bk.id").param("grace", grace).param("now", Timestamp.from(now))
                .query(Long.class).list();
        int marked = 0;
        for (long id : due) {
            try {
                Boolean done = tx.execute(s -> {
                    stays.lock(id);
                    // Checked again under the lock: the student may have checked out meanwhile.
                    if (jdbc.sql(DUE + " AND bk.id = :id").param("grace", grace).param("now", Timestamp.from(now))
                            .param("id", id).query(Long.class).optional().isEmpty()) {
                        return false;
                    }
                    jdbc.sql("UPDATE bookings SET status = 'OVERSTAY' WHERE id = ?").param(id).update();
                    audit.record("OVERSTAY_MARK", AuditTarget.booking(id), Map.of("status", "CHECKED_IN"),
                            Map.of("status", "OVERSTAY"), null);
                    return true;
                });
                marked += Boolean.TRUE.equals(done) ? 1 : 0;
            } catch (RuntimeException e) {
                log.error("Could not mark booking {} as overstaying", id, e);
            }
        }
        int reminded = remind(LocalDate.ofInstant(now, ClockConfig.ZONE));
        List<String> out = new ArrayList<>();
        if (marked > 0) {
            out.add(marked + " đơn quá hạn trả phòng");
        }
        if (reminded > 0) {
            out.add(reminded + " sinh viên quá hạn được nhắc");
        }
        return out.isEmpty() ? Optional.empty() : Optional.of(String.join("; ", out));
    }

    private int remind(LocalDate today) {
        record Due(long id, long studentId, long roomId, String roomLabel, LocalDate endDate) {}
        List<Due> due = jdbc.sql("""
                        SELECT bk.id, bk.student_id, bs.room_id, bu.code || '-' || r.room_number AS room_label, t.end_date
                        FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                        JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE bk.status = 'OVERSTAY' AND bk.overstay_reminded_on IS DISTINCT FROM ? ORDER BY bk.id""")
                .param(today).query(Due.class).list();
        int done = 0;
        for (Due d : due) {
            try {
                Boolean sent = tx.execute(s -> {
                    // Only the first tick of the day reminds; the update is the guard.
                    if (jdbc.sql("""
                                    UPDATE bookings SET overstay_reminded_on = ?
                                    WHERE id = ? AND status = 'OVERSTAY' AND overstay_reminded_on IS DISTINCT FROM ?""")
                            .params(today, d.id(), today).update() == 0) {
                        return false;
                    }
                    notifications.notify(d.studentId(), "Bạn đang ở quá hạn trả phòng",
                            "Kỳ ở của bạn tại phòng " + d.roomLabel() + " đã kết thúc ngày " + d.endDate().format(DATE)
                                    + ". Hãy trả phòng sớm: mỗi ngày ở thêm bị tính tiền quá hạn và trừ vào tiền cọc.");
                    tasks.openOverstayContact(d.roomId(), d.id());
                    return true;
                });
                done += Boolean.TRUE.equals(sent) ? 1 : 0;
            } catch (RuntimeException e) {
                log.error("Could not remind overstaying booking {}", d.id(), e);
            }
        }
        return done;
    }
}
