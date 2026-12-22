package vn.edu.fpt.campusstay.familyday;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.jobs.InstantJob;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/** Tells a student once that their guests are still inside 15 minutes after the slot ended (spec 5.4). */
@Component
class GuestOverdueJob implements InstantJob {

    private static final int GRACE_SECONDS = 15 * 60;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ClockConfig.ZONE);

    private record Late(long studentId, Instant endsAt, int guests) {}

    private final JdbcClient jdbc;
    private final NotificationService notifications;

    GuestOverdueJob(JdbcClient jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    @Override
    public String name() {
        return "GUEST_OVERDUE";
    }

    @Override
    @Transactional
    public Optional<String> run(Instant now) {
        List<Late> late = jdbc.sql("""
                        UPDATE family_day_registrations r SET reminded_at = :now
                        FROM family_day_slots sl, (SELECT registration_id, count(*) AS guests FROM family_day_guests
                                                   WHERE checked_in_at IS NOT NULL AND checked_out_at IS NULL GROUP BY registration_id) g
                        WHERE sl.id = r.slot_id AND g.registration_id = r.id AND r.reminded_at IS NULL AND sl.ends_at <= :before
                        RETURNING r.student_id, sl.ends_at, g.guests""")
                .param("now", Timestamp.from(now)).param("before", Timestamp.from(now.minusSeconds(GRACE_SECONDS))).query(Late.class).list();
        late.forEach(l -> notifications.notify(l.studentId(), "Người thân của bạn vẫn còn trong KTX", l.guests() + " người thân của bạn chưa ra, "
                + "khung giờ thăm đã kết thúc lúc " + TIME.format(l.endsAt()) + ". Hãy nhắc họ ra về qua quầy KTX."));
        return late.isEmpty() ? Optional.empty() : Optional.of("Nhắc " + late.size() + " sinh viên có người thân quá giờ thăm");
    }
}
