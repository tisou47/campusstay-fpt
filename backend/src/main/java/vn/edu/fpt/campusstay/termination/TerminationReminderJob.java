package vn.edu.fpt.campusstay.termination;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.DailyJob;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Every day past the last day to leave, until the student checks out or OverstayJob's own reminder takes over. */
@Component
class TerminationReminderJob implements DailyJob {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final StayService stays;
    private final NotificationService notifications;

    TerminationReminderJob(JdbcClient jdbc, StayService stays, NotificationService notifications) {
        this.jdbc = jdbc;
        this.stays = stays;
        this.notifications = notifications;
    }

    @Override
    public String name() {
        return "TERMINATION_REMINDER";
    }

    @Override
    public List<String> run(LocalDate day) {
        if (day.isBefore(stays.today())) {
            return List.of(); // catching up: one reminder for today is enough
        }
        record Due(long studentId, LocalDate leaveBy) {}
        List<Due> due = jdbc.sql("""
                        SELECT b.student_id, d.leave_by FROM terminations d JOIN bookings b ON b.id = d.booking_id
                        WHERE d.cancelled_at IS NULL AND d.leave_by < ? AND b.status = 'CHECKED_IN' ORDER BY d.id""")
                .param(day).query(Due.class).list();
        due.forEach(d -> notifications.notify(d.studentId(), "Bạn đã quá hạn rời ký túc xá",
                "Hạn rời là ngày " + d.leaveBy().format(DAY) + ". Hãy trả phòng ngay trên app hoặc tại quầy ký túc xá."));
        return due.isEmpty() ? List.of() : List.of(due.size() + " sinh viên quá hạn rời ký túc xá được nhắc");
    }
}
