package vn.edu.fpt.campusstay.termination;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.operations.StayService.Locked;
import vn.edu.fpt.campusstay.registration.RegistrationService;
import vn.edu.fpt.campusstay.registration.RegistrationService.NextTerm;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Buộc rời (spec 2026-12-22-cham-dut-giua-ky-design §4): the dorm manager decides that a student living here must leave by a
 * day. The status is read from the stay, never stored; the student leaves through the usual check-out.
 */
@Service
public class TerminationService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** {@code status}: OPEN, OVERDUE, LEAVING (check-out under way), LEFT or CANCELLED. */
    public record TerminationView(long id, long bookingId, String studentCode, String fullName, String termName, String room,
                                  String bedLabel, String reason, String note, LocalDate leaveBy, String status,
                                  String createdBy, Instant createdAt, String cancelledBy, Instant cancelledAt,
                                  String cancelReason) {}

    public record CreateRequest(@NotNull Long bookingId, @NotNull @Pattern(regexp = "DISCIPLINE|SCHOOL") String reason,
                                @NotNull String note, @NotNull LocalDate leaveBy) {}

    public record CancelRequest(@NotNull String reason) {}

    private static final String SELECT = """
            SELECT * FROM (
                SELECT d.id, d.booking_id, s.student_code, s.full_name, t.name AS term_name,
                       bu.code || '-' || r.room_number AS room, bs.label AS bed_label, d.reason, d.note, d.leave_by,
                       CASE WHEN d.cancelled_at IS NOT NULL THEN 'CANCELLED'
                            WHEN bk.status IN ('CHECKED_IN', 'OVERSTAY') AND d.leave_by < :today THEN 'OVERDUE'
                            WHEN bk.status IN ('CHECKED_IN', 'OVERSTAY') THEN 'OPEN'
                            WHEN bk.status IN ('CHECKOUT_PENDING', 'CHECKOUT_REVIEW') THEN 'LEAVING'
                            ELSE 'LEFT' END AS status,
                       coalesce(cu.full_name, cu.email) AS created_by, d.created_at,
                       coalesce(xu.full_name, xu.email) AS cancelled_by, d.cancelled_at, d.cancel_reason
                FROM terminations d JOIN bookings bk ON bk.id = d.booking_id JOIN students s ON s.id = bk.student_id
                JOIN academic_terms t ON t.id = bk.term_id JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                JOIN users cu ON cu.id = d.created_by LEFT JOIN users xu ON xu.id = d.cancelled_by) v""";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final StayService stays;
    private final RegistrationService registration;
    private final AuditService audit;
    private final NotificationService notifications;

    public TerminationService(JdbcClient jdbc, Clock clock, StayService stays, RegistrationService registration,
                              AuditService audit, NotificationService notifications) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.stays = stays;
        this.registration = registration;
        this.audit = audit;
        this.notifications = notifications;
    }

    @Transactional
    public TerminationView create(CreateRequest r) {
        String note = text(r.note(), "Ghi chú cho sinh viên phải dài 10–500 ký tự");
        Locked found = stays.find(r.bookingId());
        lockStudent(found.studentId());
        // Before the stay's lock: a payment locks its application, then the stay. A refusal below undoes it.
        List<NextTerm> nextTerms = registration.cancelLaterTerms(found.studentId(), found.startDate(),
                "Có quyết định phải rời ký túc xá");
        Locked b = stays.lock(r.bookingId());
        StayService.requireStatus(b, "CHECKED_IN");
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM terminations WHERE booking_id = ? AND cancelled_at IS NULL)")
                .param(b.id()).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_TERMINATED", "Sinh viên này đang có quyết định rời ký túc xá");
        }
        if (r.leaveBy().isBefore(stays.today()) || r.leaveBy().isAfter(b.endDate())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "LEAVE_BY_INVALID",
                    "Hạn rời phải từ hôm nay đến ngày kết thúc kỳ");
        }
        long id = jdbc.sql("""
                        INSERT INTO terminations (booking_id, reason, note, leave_by, created_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(b.id(), r.reason(), note, r.leaveBy(), CurrentUser.id(), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        audit.record("TERMINATION_CREATE", AuditTarget.booking(b.id()), null,
                Map.of("id", id, "reason", r.reason(), "leaveBy", r.leaveBy().toString(), "nextTerms", nextTerms), note);
        notifications.notify(b.studentId(), "Quyết định rời ký túc xá", "Bạn phải trả phòng trước hết ngày "
                + r.leaveBy().format(DAY) + ". Lý do: "
                + (r.reason().equals("DISCIPLINE") ? "kỷ luật" : "từ phía nhà trường") + ". "
                + nextTerms.stream().map(t -> "Đơn đăng ký kỳ " + t.termName() + " đã được hủy"
                        + (t.refund().signum() > 0 ? ", tiền đã trả được hoàn 100%. " : ". ")).collect(Collectors.joining()) + note);
        return view(id);
    }

    public record Preview(List<NextTerm> nextTerms) {}

    /** What {@link #create} would do to the student's later terms. */
    @Transactional(readOnly = true)
    public Preview preview(long bookingId) {
        Locked b = stays.find(bookingId);
        return new Preview(registration.laterTerms(b.studentId(), b.startDate()));
    }

    @Transactional
    public TerminationView cancel(long id, String reason) {
        String why = text(reason, "Lý do hủy phải dài 10–500 ký tự");
        long bookingId = jdbc.sql("SELECT booking_id FROM terminations WHERE id = ?").param(id).query(Long.class).optional()
                .orElseThrow(BusinessException::notFound);
        lockStudent(stays.find(bookingId).studentId());
        Locked b = stays.lock(bookingId);
        TerminationView before = view(id);
        if (!before.status().equals("OPEN") && !before.status().equals("OVERDUE")) {
            throw new BusinessException(HttpStatus.CONFLICT, "TERMINATION_CLOSED",
                    "Quyết định đã hủy hoặc sinh viên đã trả phòng, hãy tải lại");
        }
        jdbc.sql("UPDATE terminations SET cancelled_by = ?, cancelled_at = ?, cancel_reason = ? WHERE id = ?")
                .params(CurrentUser.id(), Timestamp.from(clock.instant()), why, id).update();
        audit.record("TERMINATION_CANCEL", AuditTarget.booking(b.id()), Map.of("id", id, "status", before.status()),
                Map.of("id", id, "status", "CANCELLED"), why);
        notifications.notify(b.studentId(), "Quyết định rời ký túc xá đã được hủy",
                "Bạn không còn phải rời ký túc xá theo quyết định trước. Lý do hủy: " + why);
        return view(id);
    }

    /** Overdue first, then the nearest day to leave, then what is over, newest first. */
    @Transactional(readOnly = true)
    public PageResult<TerminationView> list(String status, int page, int size) {
        String where = " WHERE (CAST(:status AS text) IS NULL OR v.status = :status)";
        Map<String, Object> params = new HashMap<>(); // the filter may be null
        params.put("status", status);
        params.put("today", stays.today());
        long total = jdbc.sql("SELECT count(*) FROM (" + SELECT + where + ") x").params(params).query(Long.class).single();
        params.put("size", size);
        params.put("offset", (long) page * size);
        return new PageResult<>(jdbc.sql(SELECT + where + """
                         ORDER BY CASE v.status WHEN 'OVERDUE' THEN 0 WHEN 'OPEN' THEN 1 ELSE 2 END,
                                  CASE WHEN v.status IN ('OVERDUE', 'OPEN') THEN v.leave_by END, v.id DESC
                         LIMIT :size OFFSET :offset""")
                .params(params).query(TerminationView.class).list(), total, page, size);
    }

    private TerminationView view(long id) {
        return jdbc.sql(SELECT + " WHERE v.id = :id").param("id", id).param("today", stays.today())
                .query(TerminationView.class).single();
    }

    /** Always first, as RegistrationService.create and room changes do. */
    private void lockStudent(long studentId) {
        jdbc.sql("SELECT id FROM students WHERE id = ? FOR NO KEY UPDATE").param(studentId).query(Long.class).single();
    }

    private static String text(String value, String problem) {
        String s = value.strip();
        if (s.length() < 10 || s.length() > 500) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", problem);
        }
        return s;
    }
}
