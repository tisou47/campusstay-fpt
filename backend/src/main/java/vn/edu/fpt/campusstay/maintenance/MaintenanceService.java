package vn.edu.fpt.campusstay.maintenance;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.CreateRequest;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.EventView;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestDetail;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestView;
import vn.edu.fpt.campusstay.operations.FileStorage;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Phiếu sửa chữa (spec 2026-12-22-bao-tri-design §4). A student living in a room (booking CHECKED_IN or OVERSTAY) reports
 * for that room and sees every ticket of it; a student who left still sees, read-only, the tickets they reported.
 */
@Service
public class MaintenanceService {

    static final String SELECT = """
            SELECT m.id, 'SC-' || lpad(m.id::text, greatest(6, length(m.id::text)), '0') AS code, m.room_id,
                   bu.code || '-' || r.room_number AS room_label, bu.id AS building_id, m.category, m.urgency, m.status,
                   m.description, m.assignee_id, u.email AS assignee_email, s.student_code AS reporter_code,
                   s.full_name AS reporter_name, m.created_at, m.resolved_at, m.confirm_by
            FROM maintenance_requests m JOIN rooms r ON r.id = m.room_id JOIN buildings bu ON bu.id = r.building_id
            JOIN students s ON s.id = m.reporter_student_id LEFT JOIN users u ON u.id = m.assignee_id""";

    /** The student's current stay: the room they live in now. */
    record Living(long bookingId, long roomId) {}

    /** The fields the rules read. */
    record Row(long id, long roomId, long reporterStudentId, String status, boolean staffMayEnter, Long assigneeId) {}

    final JdbcClient jdbc;
    final Clock clock;
    final AuditService audit;
    private final FileStorage files;

    public MaintenanceService(JdbcClient jdbc, Clock clock, AuditService audit, FileStorage files) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.files = files;
    }

    // ---- student ----

    @Transactional
    public RequestDetail create(long studentId, CreateRequest body) {
        Living living = living(studentId).orElseThrow(MaintenanceService::notLiving);
        List<UUID> photoIds = body.photoIds() == null ? List.of() : body.photoIds();
        String[] paths = files.requireCapturedPhotos(photoIds, living.bookingId(), "MAINTENANCE");
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM maintenance_request_photos WHERE file_id::text = ANY (CAST(? AS text[])))")
                .param(paths).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PHOTO", "Ảnh đã thuộc phiếu sửa chữa khác",
                    Map.of("photoIds", photoIds));
        }
        long id = jdbc.sql("""
                        INSERT INTO maintenance_requests (room_id, booking_id, reporter_student_id, category, urgency,
                                                          description, staff_may_enter, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(living.roomId(), living.bookingId(), studentId, body.category(), body.urgency(),
                        body.description().strip(), body.staffMayEnter(), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        for (UUID photo : photoIds) {
            jdbc.sql("INSERT INTO maintenance_request_photos (request_id, file_id) VALUES (?, ?)").params(id, photo).update();
        }
        event(id, CurrentUser.id(), "CREATED", null);
        audit.record("MAINTENANCE_CREATED", AuditTarget.maintenance(id), null,
                Map.of("roomId", living.roomId(), "category", body.category(), "urgency", body.urgency()), null);
        return detailForStudent(studentId, id);
    }

    @Transactional(readOnly = true)
    public List<RequestView> listForStudent(long studentId) {
        long roomId = living(studentId).map(Living::roomId).orElse(-1L);
        return jdbc.sql(SELECT + " WHERE m.reporter_student_id = ? OR m.room_id = ? ORDER BY m.id DESC")
                .params(studentId, roomId).query(RequestView.class).list();
    }

    @Transactional(readOnly = true)
    public RequestDetail getForStudent(long studentId, long id) {
        return detailForStudent(studentId, id);
    }

    @Transactional
    public RequestDetail cancelByStudent(long studentId, long id) {
        requireReporterLiving(studentId, id);
        move(id, "CANCELLED", List.of("OPEN"), "closed_at = ?", Timestamp.from(clock.instant()));
        event(id, CurrentUser.id(), "CANCELLED", null);
        audit.record("MAINTENANCE_CANCELLED", AuditTarget.maintenance(id), Map.of("status", "OPEN"),
                Map.of("status", "CANCELLED"), null);
        return detailForStudent(studentId, id);
    }

    /** The ticket as {@code studentId} may see it: 404 when it is neither theirs nor of the room they live in. */
    RequestDetail detailForStudent(long studentId, long id) {
        Row row = row(id);
        Optional<Living> living = living(studentId);
        boolean inRoom = living.isPresent() && living.get().roomId() == row.roomId();
        boolean reporter = row.reporterStudentId() == studentId;
        if (!inRoom && !reporter) {
            throw BusinessException.notFound();
        }
        List<String> actions = new ArrayList<>();
        if (inRoom && reporter) {
            switch (row.status()) {
                case "OPEN" -> actions.add("CANCEL");
                case "RESOLVED" -> actions.addAll(List.of("CONFIRM", "REOPEN"));
                default -> { }
            }
        }
        return detail(row, actions);
    }

    /** The reporter, still living in the ticket's room; otherwise 404 / 403 NOT_REPORTER / 409 NOT_LIVING. */
    Row requireReporterLiving(long studentId, long id) {
        Row row = row(id);
        Optional<Living> living = living(studentId);
        boolean inRoom = living.isPresent() && living.get().roomId() == row.roomId();
        if (row.reporterStudentId() != studentId) {
            if (!inRoom) {
                throw BusinessException.notFound();
            }
            throw new BusinessException(HttpStatus.FORBIDDEN, "NOT_REPORTER", "Chỉ người báo phiếu mới làm được thao tác này");
        }
        if (!inRoom) {
            throw notLiving();
        }
        return row;
    }

    // ---- shared ----

    Optional<Living> living(long studentId) {
        return jdbc.sql("""
                        SELECT bk.id AS booking_id, bs.room_id FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                        WHERE bk.student_id = ? AND bk.status IN ('CHECKED_IN', 'OVERSTAY') ORDER BY bk.id DESC LIMIT 1""")
                .param(studentId).query(Living.class).optional();
    }

    Row row(long id) {
        return jdbc.sql("""
                        SELECT id, room_id, reporter_student_id, status, staff_may_enter, assignee_id
                        FROM maintenance_requests WHERE id = ?""")
                .param(id).query(Row.class).optional().orElseThrow(BusinessException::notFound);
    }

    RequestDetail detail(Row row, List<String> actions) {
        RequestView view = jdbc.sql(SELECT + " WHERE m.id = ?").param(row.id()).query(RequestView.class).single();
        List<String> photos = jdbc.sql("SELECT file_id::text FROM maintenance_request_photos WHERE request_id = ? ORDER BY file_id")
                .param(row.id()).query(String.class).list();
        List<EventView> events = jdbc.sql("""
                        SELECT e.at, COALESCE(s.full_name, u.email, 'Hệ thống') AS actor_label, e.kind, e.note
                        FROM maintenance_request_events e LEFT JOIN users u ON u.id = e.actor_id
                        LEFT JOIN students s ON s.id = u.student_id
                        WHERE e.request_id = ? ORDER BY e.id""")
                .param(row.id()).query(EventView.class).list();
        return new RequestDetail(view, row.staffMayEnter(), photos, events, actions);
    }

    /**
     * {@code status} ← {@code to} when it is one of {@code from}, with the extra {@code set} clause; 409 INVALID_STATE
     * when another change got there first.
     */
    void move(long id, String to, List<String> from, String set, Object... setParams) {
        List<Object> params = new ArrayList<>();
        params.add(to);
        params.addAll(List.of(setParams));
        params.add(id);
        params.add(from.toArray(String[]::new));
        int changed = jdbc.sql("UPDATE maintenance_requests SET status = ?" + (set == null ? "" : ", " + set)
                        + " WHERE id = ? AND status = ANY (CAST(? AS text[]))")
                .params(params).update();
        if (changed == 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Phiếu không còn ở trạng thái cho phép thao tác này");
        }
    }

    void event(long requestId, Long actorId, String kind, String note) {
        jdbc.sql("INSERT INTO maintenance_request_events (request_id, at, actor_id, kind, note) VALUES (?, ?, ?, ?, ?)")
                .params(requestId, Timestamp.from(clock.instant()), actorId, kind, note).update();
    }

    static BusinessException notLiving() {
        return new BusinessException(HttpStatus.CONFLICT, "NOT_LIVING", "Bạn chỉ thao tác được với phiếu của phòng đang ở");
    }
}
