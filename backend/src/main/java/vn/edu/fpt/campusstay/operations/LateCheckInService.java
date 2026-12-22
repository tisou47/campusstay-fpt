package vn.edu.fpt.campusstay.operations;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.selfservice.NotificationService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Asking to check in after the last day (spec 2026-12-23 dang-ky-dot-2 §5): once a term, decided by the dorm manager. A
 * waiting request keeps the bed to the end of the day asked for. A request belongs to the student and the term, so it
 * follows them to another bed; the stay's row is locked before the request's.
 */
@Service
public class LateCheckInService {

    /** The days allowed are always given; {@code status}: null when this stay has no request. */
    public record LateCheckIn(boolean canRequest, LocalDate earliest, LocalDate latest, String status, LocalDate requestedOn,
                              LocalDate approvedOn, String decisionNote) {}

    /** {@code bookingId}, {@code room}, {@code bedLabel}: the student's latest stay of the term. {@code deadline}, {@code latest}: null once decided. */
    public record RequestView(long id, Long bookingId, String studentCode, String fullName, String room, String bedLabel,
                              String termName, String reason, LocalDate requestedOn, LocalDate deadline, LocalDate latest,
                              String status, LocalDate approvedOn, String decisionNote, boolean createdByStudent,
                              Instant createdAt, Instant decidedAt) {}

    public record UpcomingNoShow(StayService.BookingView booking, LocalDate deadline, LateCheckIn lateCheckIn) {}

    private record Stay(long bookingId, long studentId, long termId, LocalDate deadline, LocalDate endDate, boolean open,
                        boolean asked, String status, LocalDate requestedOn, LocalDate approvedOn, String decisionNote) {}

    private record Request(long id, long studentId, long termId, String status) {}

    private static final String OF_STAY = StayService.LATE_REQUEST_OF_STAY;

    private static final String PENDING_FROM = """
            FROM late_checkin_requests l
            JOIN bookings bk ON bk.student_id = l.student_id AND bk.term_id = l.term_id AND bk.status = 'ASSIGNED'
            JOIN academic_terms t ON t.id = l.term_id AND t.status IN ('OPEN', 'ACTIVE')
            """ + StayService.JOIN_APPLICATION;

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;
    private final StayService stays;
    private final NotificationService notifications;
    private final AuditService audit;

    public LateCheckInService(JdbcClient jdbc, Clock clock, SettingsService settings, StayService stays,
                              NotificationService notifications, AuditService audit) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.stays = stays;
        this.notifications = notifications;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- reads

    /** By booking; only ASSIGNED ones have an entry. */
    @Transactional(readOnly = true)
    public Map<Long, LateCheckIn> forBookings(Collection<Long> bookingIds) {
        Map<Long, LateCheckIn> out = new HashMap<>();
        if (!bookingIds.isEmpty()) {
            int max = settings.getInt(SettingKey.LATE_CHECKIN_MAX_DAYS);
            stays(bookingIds).forEach(s -> out.put(s.bookingId(), view(s, max)));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public List<UpcomingNoShow> upcomingNoShows() {
        List<StayService.UpcomingNoShow> rows = stays.upcomingNoShows();
        Map<Long, LateCheckIn> late = forBookings(rows.stream().map(r -> r.booking().id()).toList());
        return rows.stream().map(r -> new UpcomingNoShow(r.booking(), r.deadline(), late.get(r.booking().id()))).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        return jdbc.sql("SELECT count(*) " + PENDING_FROM + " WHERE l.status = 'PENDING' AND " + OF_STAY).query(Long.class).single();
    }

    @Transactional(readOnly = true)
    public List<RequestView> list(boolean pending) {
        int max = settings.getInt(SettingKey.LATE_CHECKIN_MAX_DAYS);
        String columns = """
                SELECT l.id, bk.id AS booking_id, s.student_code, s.full_name, bu.code || '-' || r.room_number AS room,
                       bs.label AS bed_label, t.name AS term_name, l.reason, l.requested_on, %s AS deadline, %s AS latest,
                       l.status, l.approved_on, l.decision_note, coalesce(u.student_id = l.student_id, FALSE) AS created_by_student,
                       l.created_at, l.decided_at
                """;
        String joins = """
                 JOIN students s ON s.id = l.student_id LEFT JOIN users u ON u.id = l.created_by
                LEFT JOIN bed_spaces bs ON bs.id = bk.bed_space_id LEFT JOIN rooms r ON r.id = bs.room_id
                LEFT JOIN buildings bu ON bu.id = r.building_id
                """;
        if (pending) {
            return jdbc.sql(columns.formatted(StayService.DEADLINE_SQL, "least(" + StayService.DEADLINE_SQL + " + :max, t.end_date - 1)")
                            + PENDING_FROM + joins + " WHERE l.status = 'PENDING' AND " + OF_STAY + " ORDER BY l.created_at, l.id")
                    .param("max", max).query(RequestView.class).list();
        }
        return jdbc.sql(columns.formatted("CAST(NULL AS date)", "CAST(NULL AS date)") + """
                        FROM late_checkin_requests l JOIN academic_terms t ON t.id = l.term_id
                        LEFT JOIN LATERAL (SELECT x.id, x.bed_space_id FROM bookings x WHERE x.student_id = l.student_id
                            AND x.term_id = l.term_id ORDER BY x.id DESC LIMIT 1) bk ON TRUE""" + joins
                        + " WHERE l.status <> 'PENDING' ORDER BY l.decided_at DESC, l.id DESC LIMIT 200")
                .query(RequestView.class).list();
    }

    // ---------------------------------------------------------------- writes

    /** {@code studentId}: null when staff write it down for the student. */
    @Transactional
    public LateCheckIn request(Long studentId, LateCheckInController.RequestInput in) {
        StayService.Locked b = stays.lock(in.bookingId());
        if (studentId != null && studentId != b.studentId()) {
            throw BusinessException.notFound();
        }
        int max = settings.getInt(SettingKey.LATE_CHECKIN_MAX_DAYS);
        Stay s = stays(List.of(b.id())).stream().findFirst().orElseThrow(LateCheckInService::closed);
        if (s.asked()) {
            throw new BusinessException(HttpStatus.CONFLICT, "LATE_REQUEST_EXISTS",
                    "Mỗi kỳ chỉ được xin nhận phòng muộn một lần");
        }
        if (!s.open() || stays.today().isAfter(s.deadline())) {
            throw closed();
        }
        requireDay(in.requestedOn(), s.deadline().plusDays(1), latest(s, max));
        // No unique violation to expect: a term has one ASSIGNED booking per student, and its row is locked.
        long id = jdbc.sql("""
                        INSERT INTO late_checkin_requests (student_id, term_id, reason, requested_on, created_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(s.studentId(), s.termId(), in.reason(), in.requestedOn(), CurrentUser.id(), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        audit.record("LATE_CHECKIN_REQUEST", AuditTarget.lateCheckIn(id), null,
                Map.of("bookingId", b.id(), "requestedOn", in.requestedOn().toString()), in.reason());
        return forBookings(List.of(b.id())).get(b.id());
    }

    @Transactional
    public void approve(long id, LocalDate until) {
        Request r = find(id, "");
        Stay s = lockStay(r);
        LocalDate first = s.deadline().plusDays(1);
        LocalDate today = stays.today();
        requireDay(until, first.isBefore(today) ? today : first, latest(s, settings.getInt(SettingKey.LATE_CHECKIN_MAX_DAYS)));
        jdbc.sql("UPDATE bookings SET hold_until = ? WHERE id = ?").params(until, s.bookingId()).update();
        decide(r, "APPROVED", until, null);
        notifications.inApp(r.studentId(), "Đơn xin nhận phòng muộn được duyệt",
                "Giường được giữ cho bạn tới hết ngày " + until.format(NoShowJob.DATE) + ". Tiền phòng không đổi.");
    }

    @Transactional
    public void reject(long id, String note) {
        Request r = find(id, "");
        Stay s = lockStay(r);
        decide(r, "REJECTED", null, note);
        notifications.inApp(r.studentId(), "Đơn xin nhận phòng muộn bị từ chối", "Lý do: " + note
                + ". Hạn nhận phòng vẫn là hết ngày " + s.deadline().format(NoShowJob.DATE) + ", sau đó giường sẽ được trả lại.");
    }

    // ---------------------------------------------------------------- helpers

    private Request find(long id, String lock) {
        Request r = jdbc.sql("SELECT id, student_id, term_id, status FROM late_checkin_requests WHERE id = ?" + lock).param(id)
                .query(Request.class).optional().orElseThrow(BusinessException::notFound);
        if (!r.status().equals("PENDING")) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_DECIDED", "Đơn này đã có quyết định");
        }
        return r;
    }

    /** Locks the stay the request is about, then the request, and reads both again. */
    private Stay lockStay(Request r) {
        long booking = jdbc.sql("SELECT id FROM bookings WHERE student_id = ? AND term_id = ? AND status = 'ASSIGNED'")
                .params(r.studentId(), r.termId()).query(Long.class).optional().orElseThrow(LateCheckInService::closed);
        stays.lock(booking);
        find(r.id(), " FOR UPDATE");
        return stays(List.of(booking)).stream().filter(s -> s.open() && "PENDING".equals(s.status())).findFirst()
                .orElseThrow(LateCheckInService::closed);
    }

    private void decide(Request r, String status, LocalDate approvedOn, String note) {
        jdbc.sql("""
                        UPDATE late_checkin_requests SET status = ?, approved_on = ?, decision_note = ?, decided_by = ?, decided_at = ?
                        WHERE id = ?""")
                .params(status, approvedOn, note, CurrentUser.id(), Timestamp.from(clock.instant()), r.id()).update();
        audit.record("LATE_CHECKIN_DECIDE", AuditTarget.lateCheckIn(r.id()), Map.of("status", "PENDING"),
                approvedOn == null ? Map.of("status", status) : Map.of("status", status, "approvedOn", approvedOn.toString()), note);
    }

    /** The ASSIGNED ones among these bookings. {@code open}: the student still has to check in, in a term not closed. */
    private List<Stay> stays(Collection<Long> bookingIds) {
        return jdbc.sql("""
                        SELECT bk.id AS booking_id, bk.student_id, bk.term_id, %s AS deadline, t.end_date,
                               t.status IN ('OPEN', 'ACTIVE') AND %s AS open, l.id IS NOT NULL AS asked,
                               CASE WHEN %s THEN l.status END AS status, CASE WHEN %s THEN l.requested_on END AS requested_on,
                               CASE WHEN %s THEN l.approved_on END AS approved_on, CASE WHEN %s THEN l.decision_note END AS decision_note
                        FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id %s
                        LEFT JOIN late_checkin_requests l ON l.student_id = bk.student_id AND l.term_id = bk.term_id
                        WHERE bk.id IN (:ids) AND bk.status = 'ASSIGNED'"""
                        .formatted(StayService.DEADLINE_SQL, StayService.NOT_ROLLING_OVER, OF_STAY, OF_STAY, OF_STAY, OF_STAY,
                                StayService.JOIN_APPLICATION))
                .param("ids", bookingIds).query(Stay.class).list();
    }

    private LateCheckIn view(Stay s, int max) {
        LocalDate earliest = s.deadline().plusDays(1);
        LocalDate latest = latest(s, max);
        boolean can = s.open() && !s.asked() && !stays.today().isAfter(s.deadline()) && !earliest.isAfter(latest);
        return new LateCheckIn(can, earliest, latest, s.status(), s.requestedOn(), s.approvedOn(), s.decisionNote());
    }

    private static LocalDate latest(Stay s, int max) {
        LocalDate latest = s.deadline().plusDays(max);
        return latest.isBefore(s.endDate()) ? latest : s.endDate().minusDays(1);
    }

    private static void requireDay(LocalDate day, LocalDate earliest, LocalDate latest) {
        if (day.isBefore(earliest) || day.isAfter(latest)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_DATE", "Ngày nhận phòng phải từ "
                    + earliest.format(NoShowJob.DATE) + " đến " + latest.format(NoShowJob.DATE),
                    Map.of("earliest", earliest.toString(), "latest", latest.toString()));
        }
    }

    private static BusinessException closed() {
        return new BusinessException(HttpStatus.CONFLICT, "LATE_REQUEST_CLOSED",
                "Chỉ xin và duyệt nhận phòng muộn khi sinh viên còn giường chưa nhận và còn trong hạn");
    }
}
