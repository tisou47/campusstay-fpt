package vn.edu.fpt.campusstay.familyday;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.LikePattern;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.registration.BookingStatuses;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** The front desk of a family day: finds a guest, lets them in once and out (spec 5.3). Names never reach the audit log. */
@Service
public class GuestDeskService {

    /** Guests of live registrations with the status they have at {@code :now}. */
    static final String GUESTS = """
            SELECT g0.*, r0.family_day_id, r0.slot_id, r0.student_id, s0.starts_at, s0.ends_at, d0.cancelled_at AS day_cancelled_at,
                   CASE WHEN g0.checked_out_at IS NOT NULL THEN 'LEFT'
                        WHEN g0.checked_in_at IS NOT NULL THEN CASE WHEN s0.ends_at <= :now THEN 'OVERDUE' ELSE 'INSIDE' END
                        WHEN s0.ends_at <= :now AND d0.cancelled_at IS NULL THEN 'NO_SHOW' ELSE 'NOT_ARRIVED' END AS status
            FROM family_day_guests g0 JOIN family_day_registrations r0 ON r0.id = g0.registration_id AND r0.cancelled_at IS NULL
            JOIN family_day_slots s0 ON s0.id = r0.slot_id JOIN family_days d0 ON d0.id = r0.family_day_id""";

    /** With the student and the room they still live in, null once they left. */
    private static final String ROWS = """
            SELECT g.id, g.full_name, g.relationship, g.birth_year, s.student_code, s.full_name AS student_name,
                   (SELECT bu.code || '-' || ro.room_number FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id
                    JOIN rooms ro ON ro.id = bs.room_id JOIN buildings bu ON bu.id = ro.building_id
                    WHERE b.student_id = s.id AND b.status IN (""" + BookingStatuses.STAYING_SQL + """
                    ) ORDER BY b.id DESC LIMIT 1) AS room,
                   g.slot_id, g.starts_at, g.ends_at, g.status, g.checked_in_at, g.checked_out_at, g.day_cancelled_at
            FROM (""" + GUESTS + ") g JOIN students s ON s.id = g.student_id";

    private static final int EARLY_SECONDS = 15 * 60;

    /** {@code status}: NOT_ARRIVED, INSIDE, OVERDUE, LEFT or NO_SHOW. */
    public record GuestView(long id, String fullName, String relationship, Integer birthYear, String studentCode, String studentName,
                            String room, long slotId, Instant startsAt, Instant endsAt, String status, Instant checkedInAt,
                            Instant checkedOutAt, boolean canCheckIn) {}

    private record Row(long id, String fullName, String relationship, Integer birthYear, String studentCode, String studentName,
                       String room, long slotId, Instant startsAt, Instant endsAt, String status, Instant checkedInAt,
                       Instant checkedOutAt, Instant dayCancelledAt) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final FamilyDayService days;

    GuestDeskService(JdbcClient jdbc, Clock clock, AuditService audit, FamilyDayService days) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.days = days;
    }

    @Transactional(readOnly = true)
    public PageResult<GuestView> list(long dayId, String q, Long slotId, String status, int page, int size) {
        days.view(dayId);
        String where = " WHERE g.family_day_id = :day AND (CAST(:slot AS bigint) IS NULL OR g.slot_id = :slot)"
                + " AND (CAST(:status AS text) IS NULL OR g.status = :status)"
                + " AND (CAST(:q AS text) IS NULL OR lower(g.full_name) LIKE :q OR lower(s.full_name) LIKE :q OR lower(s.student_code) LIKE :q)";
        String pattern = q == null || q.isBlank() ? null : LikePattern.contains(q);
        List<GuestView> items = query(ROWS + where + " ORDER BY g.starts_at, g.registration_id, g.id LIMIT :size OFFSET :offset", dayId, slotId, status, pattern)
                .param("size", size).param("offset", (long) page * size).query(Row.class).list().stream().map(this::view).toList();
        long total = query("SELECT count(*) FROM (" + GUESTS + ") g JOIN students s ON s.id = g.student_id" + where, dayId, slotId, status, pattern)
                .query(Long.class).single();
        return new PageResult<>(items, total, page, size);
    }

    private JdbcClient.StatementSpec query(String sql, long dayId, Long slotId, String status, String pattern) {
        return jdbc.sql(sql).param("now", now()).param("day", dayId).param("slot", slotId).param("status", status == null || status.isBlank() ? null : status).param("q", pattern);
    }

    @Transactional
    public GuestView checkIn(long id) {
        FamilyDayService.Day day = lockDayOf(id);
        FamilyDayService.requireNotCancelled(day);
        Row g = row(id);
        if (g.checkedInAt() != null) {
            throw changed();
        }
        if (!inSlotTime(g)) {
            throw FamilyDayService.conflict("NOT_IN_SLOT_TIME", "Chỉ ghi vào được từ 15 phút trước khung giờ tới khi khung giờ kết thúc");
        }
        if (g.room() == null) {
            throw FamilyDayService.conflict("STUDENT_LEFT", "Sinh viên này không còn ở KTX, không nhận khách được");
        }
        jdbc.sql("UPDATE family_day_guests SET checked_in_at = ?, checked_in_by = ? WHERE id = ?").params(now(), CurrentUser.id(), id).update();
        return done("GUEST_CHECK_IN", day.id(), id);
    }

    @Transactional
    public GuestView checkOut(long id) {
        long dayId = lockDayOf(id).id();
        requireInside(row(id));
        jdbc.sql("UPDATE family_day_guests SET checked_out_at = ?, checked_out_by = ? WHERE id = ?").params(now(), CurrentUser.id(), id).update();
        return done("GUEST_CHECK_OUT", dayId, id);
    }

    /** The desk took the wrong person: as if nobody came in. */
    @Transactional
    public GuestView undoCheckIn(long id) {
        long dayId = lockDayOf(id).id();
        requireInside(row(id));
        jdbc.sql("UPDATE family_day_guests SET checked_in_at = NULL, checked_in_by = NULL WHERE id = ?").param(id).update();
        return done("GUEST_CHECK_IN_UNDO", dayId, id);
    }

    private FamilyDayService.Day lockDayOf(long guestId) {
        long dayId = jdbc.sql("""
                        SELECT r.family_day_id FROM family_day_guests g JOIN family_day_registrations r ON r.id = g.registration_id WHERE g.id = ?""")
                .param(guestId).query(Long.class).optional().orElseThrow(BusinessException::notFound);
        return days.lock(dayId);
    }

    /** Missing: the student cancelled the registration since the desk loaded its list. */
    private Row row(long id) {
        return jdbc.sql(ROWS + " WHERE g.id = :id").param("now", now()).param("id", id).query(Row.class).optional()
                .orElseThrow(GuestDeskService::changed);
    }

    private static void requireInside(Row g) {
        if (g.checkedInAt() == null || g.checkedOutAt() != null) {
            throw changed();
        }
    }

    private static BusinessException changed() {
        return FamilyDayService.conflict("GUEST_STATE_CHANGED", "Trạng thái của khách đã đổi, hãy tải lại danh sách");
    }

    private GuestView done(String action, long dayId, long guestId) {
        audit.record(action, AuditTarget.familyDay(dayId), null, Map.of("guestId", guestId), null);
        return view(row(guestId));
    }

    private boolean inSlotTime(Row g) {
        Instant now = clock.instant();
        return !now.isBefore(g.startsAt().minusSeconds(EARLY_SECONDS)) && now.isBefore(g.endsAt());
    }

    private GuestView view(Row g) {
        return new GuestView(g.id(), g.fullName(), g.relationship(), g.birthYear(), g.studentCode(), g.studentName(), g.room(), g.slotId(),
                g.startsAt(), g.endsAt(), g.status(), g.checkedInAt(), g.checkedOutAt(),
                g.checkedInAt() == null && g.dayCancelledAt() == null && g.room() != null && inSlotTime(g));
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
