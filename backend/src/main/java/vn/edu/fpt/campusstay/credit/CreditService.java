package vn.edu.fpt.campusstay.credit;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.selfservice.NotificationService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lát 25: credit score = CREDIT_START minus the points of the violations not cancelled, computed on demand (never
 * stored, so it always matches the list). Record and cancel lock the student row like RegistrationService.create, so
 * the score in the notification is exact and an application cannot slip in between.
 */
@Service
public class CreditService {

    public record ViolationView(long id, LocalDate occurredOn, String content, int points, String recordedBy,
                                Instant recordedAt, boolean cancelled, String cancelledBy, Instant cancelledAt,
                                String cancelReason) {}

    public record CreditView(int score, int start, int minToRegister, List<ViolationView> violations) {}

    public record RecordRequest(@NotNull LocalDate occurredOn, @NotNull String content,
                                @NotNull @Min(1) @Max(100) Integer points) {}

    public record CancelRequest(@NotNull String reason) {}

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;
    private final AuditService audit;
    private final NotificationService notifications;

    public CreditService(JdbcClient jdbc, Clock clock, SettingsService settings, AuditService audit,
                         NotificationService notifications) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.audit = audit;
        this.notifications = notifications;
    }

    public int score(long studentId) {
        return settings.getInt(SettingKey.CREDIT_START) - jdbc.sql("""
                        SELECT coalesce(sum(points), 0) FROM credit_violations WHERE student_id = ? AND cancelled_at IS NULL""")
                .param(studentId).query(Integer.class).single();
    }

    @Transactional(readOnly = true)
    public CreditView view(long studentId) {
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM students WHERE id = ?)").param(studentId).query(Boolean.class).single()) {
            throw notFound();
        }
        List<ViolationView> violations = jdbc.sql("""
                        SELECT v.id, v.occurred_on, v.content, v.points, coalesce(r.full_name, r.email) AS recorded_by,
                               v.recorded_at, v.cancelled_at IS NOT NULL AS cancelled,
                               coalesce(c.full_name, c.email) AS cancelled_by, v.cancelled_at, v.cancel_reason
                        FROM credit_violations v
                        JOIN users r ON r.id = v.recorded_by
                        LEFT JOIN users c ON c.id = v.cancelled_by
                        WHERE v.student_id = ? ORDER BY v.occurred_on DESC, v.id DESC""")
                .param(studentId)
                .query((rs, i) -> new ViolationView(rs.getLong("id"), rs.getObject("occurred_on", LocalDate.class),
                        rs.getString("content"), rs.getInt("points"), rs.getString("recorded_by"),
                        rs.getTimestamp("recorded_at").toInstant(), rs.getBoolean("cancelled"), rs.getString("cancelled_by"),
                        instant(rs.getTimestamp("cancelled_at")), rs.getString("cancel_reason")))
                .list();
        return new CreditView(score(studentId), settings.getInt(SettingKey.CREDIT_START),
                settings.getInt(SettingKey.CREDIT_MIN_TO_REGISTER), violations);
    }

    @Transactional
    public CreditView record(long studentId, RecordRequest r) {
        lockStudent(studentId);
        String content = text(r.content(), "Nội dung vi phạm phải dài 10–500 ký tự");
        LocalDate today = LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
        if (r.occurredOn().isAfter(today)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "VIOLATION_DATE_IN_FUTURE",
                    "Ngày vi phạm không được sau hôm nay (" + today.format(DAY) + ")");
        }
        long id = jdbc.sql("""
                        INSERT INTO credit_violations (student_id, occurred_on, content, points, recorded_by, recorded_at)
                        VALUES (?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(studentId, r.occurredOn(), content, r.points(), CurrentUser.id(), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        Map<String, Object> after = snapshot(id, r.occurredOn(), content, r.points());
        audit.record("CREDIT_VIOLATION_RECORD", AuditTarget.student(studentId), null, after, null);
        notifications.inApp(studentId, "Bạn bị ghi vi phạm nội quy KTX", "Ngày " + r.occurredOn().format(DAY) + ": "
                + content + ". Trừ " + r.points() + " điểm, điểm uy tín còn " + score(studentId) + ".");
        return view(studentId);
    }

    @Transactional
    public CreditView cancel(long studentId, long violationId, String reason) {
        lockStudent(studentId);
        String why = text(reason, "Lý do hủy phải dài 10–500 ký tự");
        record Row(LocalDate occurredOn, String content, int points, boolean cancelled) {}
        Row v = jdbc.sql("""
                        SELECT occurred_on, content, points, cancelled_at IS NOT NULL AS cancelled
                        FROM credit_violations WHERE id = ? AND student_id = ? FOR UPDATE""")
                .params(violationId, studentId)
                .query((rs, i) -> new Row(rs.getObject("occurred_on", LocalDate.class), rs.getString("content"),
                        rs.getInt("points"), rs.getBoolean("cancelled")))
                .optional().orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "VIOLATION_NOT_FOUND",
                        "Không tìm thấy vi phạm"));
        if (v.cancelled()) {
            throw new BusinessException(HttpStatus.CONFLICT, "VIOLATION_CANCELLED", "Vi phạm này đã được hủy");
        }
        jdbc.sql("UPDATE credit_violations SET cancelled_by = ?, cancelled_at = ?, cancel_reason = ? WHERE id = ?")
                .params(CurrentUser.id(), Timestamp.from(clock.instant()), why, violationId).update();
        Map<String, Object> before = snapshot(violationId, v.occurredOn(), v.content(), v.points());
        Map<String, Object> after = new LinkedHashMap<>(before);
        after.put("cancelReason", why);
        audit.record("CREDIT_VIOLATION_CANCEL", AuditTarget.student(studentId), before, after, why);
        notifications.inApp(studentId, "Vi phạm nội quy đã được hủy", "Vi phạm ngày " + v.occurredOn().format(DAY)
                + " (trừ " + v.points() + " điểm) đã được hủy. Lý do: " + why + ". Điểm uy tín hiện là " + score(studentId) + ".");
        return view(studentId);
    }

    private void lockStudent(long studentId) {
        // NO KEY UPDATE, as RegistrationService.create: same-student requests queue, foreign-key checks do not.
        jdbc.sql("SELECT id FROM students WHERE id = ? FOR NO KEY UPDATE").param(studentId).query(Long.class)
                .optional().orElseThrow(CreditService::notFound);
    }

    private static String text(String value, String problem) {
        String s = value.strip();
        if (s.length() < 10 || s.length() > 500) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", problem);
        }
        return s;
    }

    private static Map<String, Object> snapshot(long id, LocalDate occurredOn, String content, int points) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("occurredOn", occurredOn.toString());
        m.put("content", content);
        m.put("points", points);
        return m;
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private static BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên");
    }
}
