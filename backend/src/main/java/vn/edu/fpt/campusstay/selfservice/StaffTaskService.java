package vn.edu.fpt.campusstay.selfservice;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Staff tasks (slice 13 spec 7). ROOM_CHECK: check the room a student left and change the door code; it closes once
 * both are done, in either order. DOOR_CODE: enter or change a room's code; at most one open per room.
 */
@Service
public class StaffTaskService {

    public record TaskView(long id, String type, long roomId, String roomLabel, long buildingId, String buildingCode,
                           Long bookingId, String studentCode, String fullName, Instant dueAt, boolean overdue,
                           String status, Instant inspectedAt, Instant doorCodeChangedAt, Instant doneAt, Long doneBy) {}

    private static final String SELECT = """
            SELECT st.id, st.type, st.room_id, bu.code || '-' || r.room_number AS room_label, bu.id AS building_id,
                   bu.code AS building_code, st.booking_id, s.student_code, s.full_name, st.due_at,
                   st.status = 'OPEN' AND st.due_at < :now AS overdue, st.status, st.inspected_at,
                   st.door_code_changed_at, st.done_at, st.done_by
            FROM staff_tasks st JOIN rooms r ON r.id = st.room_id JOIN buildings bu ON bu.id = r.building_id
            LEFT JOIN bookings bk ON bk.id = st.booking_id LEFT JOIN students s ON s.id = bk.student_id""";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;

    public StaffTaskService(JdbcClient jdbc, Clock clock, SettingsService settings) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
    }

    @Transactional
    public long openRoomCheck(long roomId, long bookingId) {
        return jdbc.sql("""
                        INSERT INTO staff_tasks (type, room_id, booking_id, due_at, created_at)
                        VALUES ('ROOM_CHECK', ?, ?, ?, ?) RETURNING id""")
                .params(roomId, bookingId, due(), now()).query(Long.class).single();
    }

    @Transactional
    public void openDoorCode(long roomId, Long bookingId) {
        jdbc.sql("""
                        INSERT INTO staff_tasks (type, room_id, booking_id, due_at, created_at)
                        VALUES ('DOOR_CODE', ?, ?, ?, ?)
                        ON CONFLICT (room_id) WHERE type = 'DOOR_CODE' AND status = 'OPEN' DO NOTHING""")
                .params(roomId, bookingId, due(), now()).update();
    }

    /** Slice 14 spec 4.1: a dispute of the check-out of {@code reviewBookingId} for the manager; one open at a time. */
    @Transactional
    public void openDispute(long roomId, long reviewBookingId) {
        jdbc.sql("""
                        INSERT INTO staff_tasks (type, room_id, booking_id, due_at, created_at)
                        VALUES ('DISPUTE', ?, ?, ?, ?)
                        ON CONFLICT (booking_id) WHERE type = 'DISPUTE' AND status = 'OPEN' DO NOTHING""")
                .params(roomId, reviewBookingId, due(), now()).update();
    }

    /** Slice 14 spec 5.1: staff contact a student staying past the term; one open task per booking. */
    @Transactional
    public void openOverstayContact(long roomId, long bookingId) {
        jdbc.sql("""
                        INSERT INTO staff_tasks (type, room_id, booking_id, due_at, created_at)
                        VALUES ('OVERSTAY_CONTACT', ?, ?, ?, ?)
                        ON CONFLICT (booking_id) WHERE type = 'OVERSTAY_CONTACT' AND status = 'OPEN' DO NOTHING""")
                .params(roomId, bookingId, due(), now()).update();
    }

    @Transactional
    public void closeDispute(long reviewBookingId) {
        jdbc.sql("""
                        UPDATE staff_tasks SET status = 'DONE', done_at = ?, done_by = ?
                        WHERE booking_id = ? AND type = 'DISPUTE' AND status = 'OPEN'""")
                .params(now(), CurrentUser.id(), reviewBookingId).update();
    }

    /** The overstaying student left (slice 14 spec 5.1): nobody needs to chase them any more. */
    @Transactional
    public void closeOverstay(long bookingId) {
        jdbc.sql("""
                        UPDATE staff_tasks SET status = 'DONE', done_at = ?, done_by = ?
                        WHERE booking_id = ? AND type = 'OVERSTAY_CONTACT' AND status = 'OPEN'""")
                .params(now(), CurrentUser.id(), bookingId).update();
    }

    /** The clerk confirmed the check-out review of the booking. */
    @Transactional
    public void markInspected(long bookingId) {
        jdbc.sql("""
                        UPDATE staff_tasks SET inspected_at = :now,
                            status = CASE WHEN door_code_changed_at IS NOT NULL THEN 'DONE' ELSE status END,
                            done_at = CASE WHEN door_code_changed_at IS NOT NULL THEN CAST(:now AS timestamptz) END,
                            done_by = CASE WHEN door_code_changed_at IS NOT NULL THEN CAST(:by AS bigint) END
                        WHERE booking_id = :booking AND type = 'ROOM_CHECK' AND status = 'OPEN'""")
                .param("now", now()).param("by", CurrentUser.id()).param("booking", bookingId).update();
    }

    /** The room's door code was just changed: closes its DOOR_CODE tasks and the ROOM_CHECKs already inspected. */
    @Transactional
    public void markDoorCodeChanged(long roomId) {
        jdbc.sql("""
                        UPDATE staff_tasks SET door_code_changed_at = CASE WHEN type = 'ROOM_CHECK' THEN CAST(:now AS timestamptz) END,
                            status = CASE WHEN type = 'DOOR_CODE' OR inspected_at IS NOT NULL THEN 'DONE' ELSE status END,
                            done_at = CASE WHEN type = 'DOOR_CODE' OR inspected_at IS NOT NULL THEN CAST(:now AS timestamptz) END,
                            done_by = CASE WHEN type = 'DOOR_CODE' OR inspected_at IS NOT NULL THEN CAST(:by AS bigint) END
                        WHERE room_id = :room AND status = 'OPEN'""")
                .param("now", now()).param("by", CurrentUser.id()).param("room", roomId).update();
    }

    @Transactional(readOnly = true)
    public List<TaskView> list(Long buildingId, String type, String status, Boolean overdue, boolean myBuildings) {
        // Nobody's buildings: no filter (nhan-vien-theo-khu decision 8).
        Long[] mine = myBuildings ? jdbc.sql("SELECT building_id FROM staff_buildings WHERE user_id = ?").param(CurrentUser.id())
                .query(Long.class).list().toArray(Long[]::new) : new Long[0];
        return jdbc.sql(SELECT + " " + """
                        WHERE (CAST(:building AS bigint) IS NULL OR bu.id = :building)
                          AND (cardinality(CAST(:mine AS bigint[])) = 0 OR bu.id = ANY (CAST(:mine AS bigint[])))
                          AND (CAST(:type AS text) IS NULL OR st.type = :type)
                          AND (CAST(:status AS text) IS NULL OR st.status = :status)
                          AND (CAST(:overdue AS boolean) IS NULL OR (st.status = 'OPEN' AND st.due_at < :now) = :overdue)
                        ORDER BY st.due_at, st.id LIMIT 500""")
                .param("building", buildingId).param("mine", mine).param("type", type).param("status", status).param("overdue", overdue)
                .param("now", now()).query(TaskView.class).list();
    }

    @Transactional(readOnly = true)
    public TaskView get(long id) {
        return jdbc.sql(SELECT + " WHERE st.id = :id").param("id", id).param("now", now()).query(TaskView.class)
                .optional().orElseThrow(BusinessException::notFound);
    }

    @Transactional(readOnly = true)
    public long overdueCount() {
        return jdbc.sql("SELECT count(*) FROM staff_tasks WHERE status = 'OPEN' AND due_at < ?").param(now())
                .query(Long.class).single();
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }

    private Timestamp due() {
        return Timestamp.from(clock.instant().plus(Duration.ofHours(settings.getInt(SettingKey.CHECKOUT_TASK_HOURS))));
    }
}
