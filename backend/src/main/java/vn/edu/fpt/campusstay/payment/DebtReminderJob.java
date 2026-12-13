package vn.edu.fpt.campusstay.payment;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.jobs.DailyJob;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static vn.edu.fpt.campusstay.selfservice.CheckoutReviewService.vnd;

/**
 * Lát 23 (BR-BT-06), for day d: a student holding no bed with an open bill overdue by d gets a push and an email, then
 * again every 30 days ({@code students.debt_reminded_on}) until nothing is owed. Registration invoices are not debts:
 * their application lapses instead.
 */
@Component
class DebtReminderJob implements DailyJob {

    private final JdbcClient jdbc;
    private final NotificationService notifications;
    private final DebtMailer mailer;
    private final Clock clock;

    DebtReminderJob(JdbcClient jdbc, NotificationService notifications, DebtMailer mailer, Clock clock) {
        this.clock = clock;
        this.jdbc = jdbc;
        this.notifications = notifications;
        this.mailer = mailer;
    }

    static String message(BigDecimal owed, int invoices) {
        return "Bạn còn nợ KTX " + vnd(owed) + " ₫ (" + invoices + " hóa đơn). Vào ứng dụng CampusStay để thanh toán.";
    }

    @Override
    public String name() {
        return "DEBT_REMINDER";
    }

    @Override
    public List<String> run(LocalDate day) {
        // Review: a catch-up over many days reminds once, today, not once per past milestone in the same minute.
        if (day.isBefore(LocalDate.now(clock))) {
            return List.of();
        }
        record Debtor(long id, String email, String fullName, BigDecimal owed, int invoices) {}
        List<Debtor> due = jdbc.sql("""
                        SELECT s.id, s.email, s.full_name, sum(i.amount - i.paid_amount) AS owed, count(*) AS invoices
                        FROM students s JOIN invoices i ON i.student_id = s.id
                        WHERE i.status IN ('UNPAID', 'PARTIALLY_PAID') AND i.kind <> 'REGISTRATION'
                          AND (s.debt_reminded_on IS NULL OR s.debt_reminded_on <= :last)
                          AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.student_id = s.id
                                          AND b.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                ))
                        GROUP BY s.id, s.email, s.full_name
                        HAVING bool_or(i.due_at < :nextDay)
                        ORDER BY s.id""")
                .param("last", day.minusDays(30))
                .param("nextDay", Timestamp.from(day.plusDays(1).atStartOfDay(ClockConfig.ZONE).toInstant()))
                .query(Debtor.class).list();
        for (Debtor d : due) {
            jdbc.sql("UPDATE students SET debt_reminded_on = ? WHERE id = ?").params(day, d.id()).update();
            notifications.inApp(d.id(), "Nhắc nợ ký túc xá", message(d.owed(), d.invoices()));
            mailer.monthlyReminder(d.email(), d.fullName(), d.owed(), d.invoices());
        }
        return due.isEmpty() ? List.of() : List.of("Nhắc nợ " + due.size() + " sinh viên đã rời KTX");
    }
}
