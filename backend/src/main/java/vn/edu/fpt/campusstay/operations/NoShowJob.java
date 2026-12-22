package vn.edu.fpt.campusstay.operations;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.DailyJob;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Spec slice 7 §6, for day d: an ASSIGNED booking of a started term (OPEN or ACTIVE: the status job may run after
 * this one on the start day) with d past its last day to check in (see StayService.LOST_SQL) becomes NO_SHOW, its bed goes back and money is
 * settled; three days before that last day the report warns and each student gets a reminder email.
 */
@Component
class NoShowJob implements DailyJob {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final StayService stays;
    private final StayMailer mailer;
    private final NotificationService notifications;

    NoShowJob(JdbcClient jdbc, StayService stays, StayMailer mailer,
              NotificationService notifications) {
        this.jdbc = jdbc;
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
        List<String> out = new ArrayList<>();
        record Due(long id, String termName) {}
        // CLOSED too: catching up several days, the status job may have closed the term before this one runs.
        List<Due> due = jdbc.sql("""
                        SELECT bk.id, t.name AS term_name FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id %s
                        WHERE bk.status = 'ASSIGNED' AND t.status IN ('OPEN', 'ACTIVE', 'CLOSED') AND %s
                          AND""".formatted(StayService.JOIN_APPLICATION, StayService.LOST_SQL) + StayService.NOT_ROLLING_OVER + """

                        ORDER BY bk.id""")
                .param("day", day).query(Due.class).list();
        due.forEach(d -> stays.noShow(d.id(), day));
        due.stream().collect(Collectors.groupingBy(Due::termName, Collectors.counting())).forEach((term, n) ->
                out.add("Kỳ " + term + ": " + n + " booking không đến nhận phòng, giường được trả lại"));

        record Remind(long id, long studentId, String email, String fullName, String termName, LocalDate deadline) {}
        List<Remind> remind = jdbc.sql("""
                        SELECT bk.id, bk.student_id, s.email, s.full_name, t.name AS term_name, %s AS deadline
                        FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id JOIN students s ON s.id = bk.student_id %s
                        WHERE bk.status = 'ASSIGNED' AND t.status IN ('OPEN', 'ACTIVE') AND %s - 3 = ?
                          AND""".formatted(StayService.DEADLINE_SQL, StayService.JOIN_APPLICATION, StayService.DEADLINE_SQL) + StayService.NOT_ROLLING_OVER + """

                        ORDER BY bk.id""")
                .param(day).query(Remind.class).list();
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
