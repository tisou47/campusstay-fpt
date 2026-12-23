package vn.edu.fpt.campusstay.selfservice;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.fpt.campusstay.common.BackgroundMail;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * In-app notifications, each also pushed to the student's phones (slice 18) and, through {@link #notify}, emailed
 * (slice 13 spec 3.5). Pushes and emails leave only once the business change commits.
 */
@Service
public class NotificationService {

    public record NotificationView(long id, String title, String body, boolean read, Instant createdAt) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final BackgroundMail mail;
    private final DeviceService devices;
    private final String from;

    public NotificationService(JdbcClient jdbc, Clock clock, BackgroundMail mail, DeviceService devices,
                               @Value("${app.otp.mail-from}") String from) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.mail = mail;
        this.devices = devices;
        this.from = from;
    }

    @Transactional
    public void notify(long studentId, String title, String body) {
        String email = jdbc.sql("SELECT email FROM students WHERE id = ?").param(studentId).query(String.class).single();
        inApp(studentId, title, body);
        afterCommit(() -> send(email, title, body));
    }

    /** Without the email: the event has its own, or is not worth one. */
    @Transactional
    public void inApp(long studentId, String title, String body) {
        jdbc.sql("INSERT INTO notifications (student_id, title, body, created_at) VALUES (?, ?, ?, ?)")
                .params(studentId, title, body, Timestamp.from(clock.instant())).update();
        afterCommit(() -> devices.push(studentId, title, body));
    }

    /** Only the push: the text itself is kept elsewhere (bảng tin). */
    public void pushOnly(List<Long> studentIds, String title, String body) {
        afterCommit(() -> studentIds.forEach(id -> devices.push(id, title, body)));
    }

    /** The manager recorded a refund as sent. The bank reference stays off the lock screen. */
    @Transactional
    public void refunded(long studentId, BigDecimal amount, LocalDate on) {
        inApp(studentId, "Đã chuyển tiền hoàn cho bạn", "Quản lý KTX đã chuyển khoản hoàn " + CheckoutReviewService.vnd(amount)
                + " ₫ ngày " + on.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ".");
    }

    /** Lát 26 dòng 82: the bank returned a refund; the student checks the account they gave. */
    public void refundBounced(long studentId, BigDecimal amount) {
        inApp(studentId, "Chuyển tiền hoàn không thành công", "Ngân hàng trả lại khoản hoàn " + CheckoutReviewService.vnd(amount)
                + " ₫. Hãy kiểm tra và nhập lại số tài khoản nhận hoàn.");
    }

    private static void afterCommit(Runnable send) {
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
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject(title);
        m.setText(body);
        mail.send(m);
    }
}
