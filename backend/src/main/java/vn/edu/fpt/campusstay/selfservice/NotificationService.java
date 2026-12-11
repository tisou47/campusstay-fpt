package vn.edu.fpt.campusstay.selfservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * In-app notifications, each also emailed (slice 13 spec 3.5). The email leaves only once the business change commits,
 * and a failure to send is only logged, like {@code StayMailer}.
 */
@Service
public class NotificationService {

    public record NotificationView(long id, String title, String body, boolean read, Instant createdAt) {}

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final JavaMailSender mail;
    private final String from;

    public NotificationService(JdbcClient jdbc, Clock clock, JavaMailSender mail, @Value("${app.otp.mail-from}") String from) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.mail = mail;
        this.from = from;
    }

    @Transactional
    public void notify(long studentId, String title, String body) {
        String email = jdbc.sql("SELECT email FROM students WHERE id = ?").param(studentId).query(String.class).single();
        jdbc.sql("INSERT INTO notifications (student_id, title, body, created_at) VALUES (?, ?, ?, ?)")
                .params(studentId, title, body, Timestamp.from(clock.instant())).update();
        Runnable send = () -> send(email, title, body);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationView> list(long studentId) {
        return jdbc.sql("""
                        SELECT id, title, body, read_at IS NOT NULL AS read, created_at FROM notifications
                        WHERE student_id = ? ORDER BY created_at DESC, id DESC LIMIT 100""")
                .param(studentId).query(NotificationView.class).list();
    }

    @Transactional
    public void markRead(long studentId, long id) {
        int n = jdbc.sql("UPDATE notifications SET read_at = coalesce(read_at, ?) WHERE id = ? AND student_id = ?")
                .params(Timestamp.from(clock.instant()), id, studentId).update();
        if (n == 0) {
            throw BusinessException.notFound();
        }
    }

    private void send(String to, String title, String body) {
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(to);
            m.setSubject(title);
            m.setText(body);
            mail.send(m);
        } catch (RuntimeException e) {
            log.error("Could not send the notification email to {}", to, e);
        }
    }
}
