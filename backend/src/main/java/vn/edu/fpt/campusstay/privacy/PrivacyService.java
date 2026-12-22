package vn.edu.fpt.campusstay.privacy;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The privacy notice, the student's own data, and erasure on request (spec 2026-12-23 quyen-rieng-tu). */
@Service
public class PrivacyService {

    /** Change it together with the notice text of the web and the app: everyone is asked to read again. */
    static final String NOTICE_VERSION = "2026-12-2";
    static final String ERASED_NAME = "Sinh viên đã xóa dữ liệu";

    public record Erasure(long id, String status, String reason, Instant requestedAt, Instant decidedAt, String note) {}

    public record PrivacyView(String noticeVersion, String readVersion, Instant readAt, Erasure erasure, List<String> blockers) {}

    public record RequestView(long id, long studentId, String studentCode, String fullName, String reason, String status,
                              Instant requestedAt, Instant decidedAt, String decidedBy, String note, List<String> blockers) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final NotificationService notifications;
    private final ErasureBlockers blockers;
    private final PersonalDataExport export;

    PrivacyService(JdbcClient jdbc, Clock clock, AuditService audit, NotificationService notifications,
                   ErasureBlockers blockers, PersonalDataExport export) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.notifications = notifications;
        this.blockers = blockers;
        this.export = export;
    }

    // ---- the student ----

    @Transactional(readOnly = true)
    public PrivacyView view(long studentId) {
        record Read(String version, Instant readAt) {}
        Optional<Read> read = jdbc.sql("""
                        SELECT version, read_at FROM privacy_notice_reads WHERE student_id = ? ORDER BY read_at DESC LIMIT 1""")
                .param(studentId).query(Read.class).optional();
        Erasure erasure = jdbc.sql("""
                        SELECT id, status, reason, requested_at, decided_at, note FROM erasure_requests
                        WHERE student_id = ? ORDER BY id DESC LIMIT 1""")
                .param(studentId).query(Erasure.class).optional().orElse(null);
        return new PrivacyView(NOTICE_VERSION, read.map(Read::version).orElse(null), read.map(Read::readAt).orElse(null),
                erasure, blockers.of(studentId));
    }

    @Transactional
    public void readNotice(long studentId, String version) {
        if (!NOTICE_VERSION.equals(version)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOTICE_OUTDATED",
                    "Thông báo vừa có bản mới, hãy tải lại trang để đọc");
        }
        jdbc.sql("INSERT INTO privacy_notice_reads (student_id, version, read_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                .params(studentId, version, now()).update();
    }

    @Transactional
    public byte[] export(long studentId) {
        audit.record("PERSONAL_DATA_EXPORT", AuditTarget.student(studentId), null, null, null);
        return export.of(studentId);
    }

    @Transactional
    public PrivacyView request(long studentId, String reason) {
        lock(studentId);
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM erasure_requests WHERE student_id = ? AND status = 'PENDING')")
                .param(studentId).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.CONFLICT, "ERASURE_PENDING", "Bạn đã gửi yêu cầu, đang chờ quản lý duyệt");
        }
        checkBlockers(studentId);
        long id = jdbc.sql("INSERT INTO erasure_requests (student_id, reason, requested_at) VALUES (?, ?, ?) RETURNING id")
                .params(studentId, reason, now()).query(Long.class).single();
        audit.record("ERASURE_REQUEST", AuditTarget.student(studentId), null, Map.of("requestId", id), null);
        return view(studentId);
    }

    // ---- the manager ----

    @Transactional(readOnly = true)
    public List<RequestView> list(boolean pending) {
        return jdbc.sql("""
                        SELECT e.id, e.student_id, s.student_code, s.full_name, e.reason, e.status, e.requested_at, e.decided_at,
                               coalesce(u.full_name, u.email) AS decided_by, e.note
                        FROM erasure_requests e JOIN students s ON s.id = e.student_id LEFT JOIN users u ON u.id = e.decided_by
                        WHERE (e.status = 'PENDING') = :pending
                        ORDER BY CASE WHEN :pending THEN e.id END, e.decided_at DESC, e.id DESC""")
                .param("pending", pending)
                .query((rs, i) -> new RequestView(rs.getLong("id"), rs.getLong("student_id"), rs.getString("student_code"),
                        rs.getString("full_name"), rs.getString("reason"), rs.getString("status"),
                        rs.getTimestamp("requested_at").toInstant(),
                        pending ? null : rs.getTimestamp("decided_at").toInstant(), rs.getString("decided_by"),
                        rs.getString("note"), pending ? blockers.of(rs.getLong("student_id")) : List.of()))
                .list();
    }

    @Transactional
    public void reject(long id, String note) {
        long studentId = decide(id, "REJECTED", note);
        audit.record("ERASURE_REJECT", AuditTarget.student(studentId), null, Map.of("requestId", id), note);
        notifications.notify(studentId, "Yêu cầu xóa dữ liệu bị từ chối", "Quản lý KTX chưa duyệt yêu cầu xóa dữ liệu của bạn. Lý do: " + note);
    }

    /** Anonymises: the person goes, the papers stay under the MSSV (spec 5.3.4). Cannot be undone. */
    @Transactional
    public void approve(long id, String note) {
        long studentId = decide(id, "COMPLETED", note);
        checkBlockers(studentId);
        // Reads the address now, mails it after the commit; the in-app copy goes with the others below.
        notifications.notify(studentId, "Dữ liệu của bạn đã được xóa", "Quản lý KTX đã duyệt yêu cầu xóa dữ liệu của bạn. "
                + "Tài khoản CampusStay của bạn đã đóng. Hóa đơn, lượt ở, ảnh và nhật ký vẫn được giữ kèm MSSV.");
        String email = "xoa-" + studentId + "@xoa.invalid";
        jdbc.sql("""
                        UPDATE students SET full_name = ?, email = ?, lifestyle = NULL, lifestyle_updated_at = NULL, erased_at = ?,
                            updated_at = now() WHERE id = ?""").params(ERASED_NAME, email, now(), studentId).update();
        jdbc.sql("UPDATE users SET enabled = FALSE, email = ?, token_version = token_version + 1 WHERE student_id = ?")
                .params(email, studentId).update();
        jdbc.sql("DELETE FROM otp_codes WHERE user_id IN (SELECT id FROM users WHERE student_id = ?)").param(studentId).update();
        for (String table : List.of("refund_accounts", "device_tokens", "notifications", "privacy_notice_reads")) {
            jdbc.sql("DELETE FROM " + table + " WHERE student_id = ?").param(studentId).update();
        }
        // The name was copied to these two places: the kept result of an allocation, and the invitations to swap beds.
        jdbc.sql("""
                        UPDATE allocation_batches SET result = jsonb_set(result, '{clusters}', (
                            SELECT jsonb_agg(CASE WHEN c #> ARRAY['students', :id] IS NULL THEN c
                                             ELSE jsonb_set(c, ARRAY['students', :id, 'fullName'], to_jsonb(CAST(:name AS text))) END ORDER BY n)
                            FROM jsonb_array_elements(result -> 'clusters') WITH ORDINALITY x (c, n)))
                        WHERE EXISTS (SELECT 1 FROM jsonb_array_elements(result -> 'clusters') c WHERE c #> ARRAY['students', :id] IS NOT NULL)""")
                .param("id", String.valueOf(studentId)).param("name", ERASED_NAME).update();
        jdbc.sql("""
                        UPDATE notifications n SET body = :name || substr(n.body, strpos(n.body, ' (' || s.student_code || ')'))
                        FROM students s WHERE s.id = :id AND n.title LIKE 'Lời mời hoán đổi giường %'
                          AND strpos(n.body, ' (' || s.student_code || ')') > 0""")
                .param("id", studentId).param("name", ERASED_NAME).update();
        jdbc.sql("""
                        UPDATE family_day_guests SET full_name = NULL, relationship = NULL, birth_year = NULL
                        WHERE registration_id IN (SELECT id FROM family_day_registrations WHERE student_id = ?)""")
                .param(studentId).update();
        // Nobody can cancel for a closed account, so the places of a visit still to come are given back here.
        jdbc.sql("""
                        UPDATE family_day_registrations r SET cancelled_at = :now
                        WHERE r.student_id = :id AND r.cancelled_at IS NULL
                          AND EXISTS (SELECT 1 FROM family_day_slots s WHERE s.id = r.slot_id AND s.ends_at > :now)
                          AND NOT EXISTS (SELECT 1 FROM family_day_guests g WHERE g.registration_id = r.id AND g.checked_in_at IS NOT NULL)""")
                .param("now", now()).param("id", studentId).update();
        audit.record("PERSONAL_DATA_ERASE", AuditTarget.student(studentId), null, Map.of("requestId", id), note);
    }

    /** Locks the student first, as registering and paying do, then takes the request if nobody decided it yet. */
    private long decide(long id, String status, String note) {
        long studentId = jdbc.sql("SELECT student_id FROM erasure_requests WHERE id = ?").param(id).query(Long.class).optional()
                .orElseThrow(BusinessException::notFound);
        lock(studentId);
        int taken = jdbc.sql("""
                        UPDATE erasure_requests SET status = ?, note = ?, decided_by = ?, decided_at = ?
                        WHERE id = ? AND status = 'PENDING'""")
                .params(status, note, CurrentUser.id(), now(), id).update();
        if (taken == 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_DECIDED", "Yêu cầu này đã được quyết định, hãy tải lại trang");
        }
        return studentId;
    }

    private void checkBlockers(long studentId) {
        List<String> reasons = blockers.of(studentId);
        if (!reasons.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "ERASURE_BLOCKED",
                    "Chưa xóa được dữ liệu: " + String.join("; ", reasons), Map.of("reasons", reasons));
        }
    }

    /**
     * The student, then their applications: a late payment, which locks only the application, may still turn it into a
     * bed. NO KEY, so that payment can add its booking while this waits for it.
     */
    private void lock(long studentId) {
        jdbc.sql("SELECT id FROM students WHERE id = ? FOR NO KEY UPDATE").param(studentId).query(Long.class).single();
        jdbc.sql("SELECT id FROM room_applications WHERE student_id = ? ORDER BY id FOR UPDATE").param(studentId).query(Long.class).list();
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
