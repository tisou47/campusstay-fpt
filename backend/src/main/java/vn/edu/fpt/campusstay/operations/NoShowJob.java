package vn.edu.fpt.campusstay.operations;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.DailyJob;
import vn.edu.fpt.campusstay.selfservice.NotificationService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Spec slice 7 §6, for day d: an ASSIGNED booking of a started term (OPEN or ACTIVE: the status job may run after
 * this one on the start day) with d > start_date + NO_SHOW_DAYS becomes NO_SHOW, its bed goes back and money is
 * settled; on d = start_date + NO_SHOW_DAYS − 3 the report warns and each student gets a reminder email.
 */
@Component
class NoShowJob implements DailyJob {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final SettingsService settings;
    private final StayService stays;
    private final StayMailer mailer;
    private final NotificationService notifications;

    NoShowJob(JdbcClient jdbc, SettingsService settings, StayService stays, StayMailer mailer,
              NotificationService notifications) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.stays = stays;
        this.mailer = mailer;
        this.notifications = notifications;
    }

    @Override
    public String name() {
        return "NO_SHOW";
    }

    @Override
    public List<String> run(LocalDate day) {
        int days = settings.getInt(SettingKey.NO_SHOW_DAYS);
        List<String> out = new ArrayList<>();
        record Due(long id, String termName) {}
        List<Due> due = jdbc.sql("""
                        SELECT bk.id, t.name AS term_name FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id
                        WHERE bk.status = 'ASSIGNED' AND t.status IN ('OPEN', 'ACTIVE') AND t.start_date + ? < ?
                          AND""" + StayService.NOT_ROLLING_OVER + """

                        ORDER BY bk.id""")
                .params(days, day).query(Due.class).list();
        due.forEach(d -> stays.noShow(d.id()));
        due.stream().collect(Collectors.groupingBy(Due::termName, Collectors.counting())).forEach((term, n) ->
                out.add("Kỳ " + term + ": " + n + " booking không đến nhận phòng, giường được trả lại"));

        record Remind(long id, long studentId, String email, String fullName, String termName, LocalDate deadline) {}
        List<Remind> remind = jdbc.sql("""
                        SELECT bk.id, bk.student_id, s.email, s.full_name, t.name AS term_name, t.start_date + ? AS deadline
                        FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id JOIN students s ON s.id = bk.student_id
                        WHERE bk.status = 'ASSIGNED' AND t.status IN ('OPEN', 'ACTIVE') AND t.start_date + ? - 3 = ?
                          AND""" + StayService.NOT_ROLLING_OVER + """

                        ORDER BY bk.id""")
                .params(days, days, day).query(Remind.class).list();
        Map<String, Long> perTerm = remind.stream().collect(Collectors.groupingBy(Remind::termName, Collectors.counting()));
        perTerm.forEach((term, n) -> out.add("Cảnh báo: kỳ " + term + " còn " + n + " sinh viên chưa nhận phòng, hạn chót "
                + remind.stream().filter(r -> r.termName().equals(term)).findFirst().orElseThrow().deadline().format(DATE)));
        remind.forEach(r -> {
            mailer.noShowReminder(r.email(), r.fullName(), r.termName(), r.deadline());
            notifications.inApp(r.studentId(), "Nhắc nhận phòng kỳ " + r.termName(), "Bạn chưa nhận phòng. Hạn chót là hết ngày "
                    + r.deadline().format(DATE) + ", sau đó giường sẽ được trả lại.");
        });
        return out;
    }
}
