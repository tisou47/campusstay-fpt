package vn.edu.fpt.campusstay.announcement;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Bảng tin (spec 2026-12-22-bang-tin-design §4): the dorm manager posts, students read. A post is stored once; who sees
 * it is decided when they look, so a student who moves in later sees it and a removed one is gone at once.
 */
@Service
public class AnnouncementService {

    /** Whether {@code announcements a} is meant for {@code students s}. EXISTS: many stays never repeat a row. */
    static final String AUDIENCE = """
            (a.audience = 'ALL' OR EXISTS (
                SELECT 1 FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id JOIN rooms r ON r.id = bs.room_id
                WHERE b.student_id = s.id AND b.status IN ('CHECKED_IN', 'OVERSTAY')
                  AND (a.audience = 'RESIDENTS' OR EXISTS (SELECT 1 FROM announcement_buildings x
                       WHERE x.announcement_id = a.id AND x.building_id = r.building_id))))""";

    /** Neither removed nor past its last day. */
    private static final String SHOWN = "(a.removed_at IS NULL AND (a.expires_on IS NULL OR a.expires_on >= :today))";

    private static final int STUDENT_LIMIT = 50;

    public record StudentView(long id, String category, String title, String body, boolean pinned, boolean read,
                              Instant createdAt) {}

    /** {@code status}: ACTIVE, EXPIRED or REMOVED. */
    public record AdminView(long id, String category, String audience, List<String> buildingCodes, String title, String body,
                            boolean pinned, String status, String createdBy, Instant createdAt, LocalDate expiresOn,
                            Instant removedAt, long readCount) {}

    /** {@code buildingIds} is for BUILDINGS only, which needs at least one; the others ignore it. */
    public record CreateRequest(@NotNull @Pattern(regexp = "REGISTRATION|FINANCE|RULES|OPERATIONS") String category,
                                @NotNull @Pattern(regexp = "ALL|RESIDENTS|BUILDINGS") String audience,
                                List<@NotNull Long> buildingIds, @NotBlank @Size(max = 200) String title,
                                @NotBlank @Size(max = 4000) String body, Boolean pinned, LocalDate expiresOn) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final NotificationService notifications;

    public AnnouncementService(JdbcClient jdbc, Clock clock, AuditService audit, NotificationService notifications) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.notifications = notifications;
    }

    // ---- manager ----

    @Transactional
    public AdminView create(CreateRequest body) {
        boolean byBuilding = body.audience().equals("BUILDINGS");
        if (byBuilding && (body.buildingIds() == null || body.buildingIds().isEmpty())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "BUILDINGS_REQUIRED", "Chọn ít nhất một tòa");
        }
        if (body.expiresOn() != null && body.expiresOn().isBefore(today())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "EXPIRY_IN_PAST", "Ngày hết hạn phải từ hôm nay trở đi");
        }
        long id = jdbc.sql("""
                        INSERT INTO announcements (category, audience, title, body, pinned, expires_on, created_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(body.category(), body.audience(), body.title().strip(), body.body().strip(), Boolean.TRUE.equals(body.pinned()),
                        body.expiresOn(), CurrentUser.id(), Timestamp.from(clock.instant()))
                .query(Long.class).single();
        if (byBuilding) {
            for (long building : new TreeSet<>(body.buildingIds())) {
                int n = jdbc.sql("INSERT INTO announcement_buildings (announcement_id, building_id) SELECT ?, id FROM buildings WHERE id = ?")
                        .params(id, building).update();
                if (n == 0) {
                    throw BusinessException.notFound();
                }
            }
        }
        AdminView view = view(id);
        audit.record("ANNOUNCEMENT_CREATE", AuditTarget.announcement(id), null,
                Map.of("title", view.title(), "audience", view.audience(), "buildings", view.buildingCodes()), null);
        notifications.pushOnly(phoneOwners(id), view.title(), view.body());
        return view;
    }

    /** Students the post is meant for now who can sign in and have a phone. */
    private List<Long> phoneOwners(long id) {
        return jdbc.sql("SELECT s.id FROM students s JOIN users u ON u.student_id = s.id AND u.enabled JOIN announcements a ON a.id = ? WHERE "
                        + AUDIENCE + " AND EXISTS (SELECT 1 FROM device_tokens d WHERE d.student_id = s.id) ORDER BY s.id")
                .param(id).query(Long.class).list();
    }

    /** {@code status}: ACTIVE (shown now), CLOSED (removed or expired) or null for all. */
    @Transactional(readOnly = true)
    public PageResult<AdminView> list(String status, int page, int size) {
        String where = " WHERE (CAST(:status AS text) IS NULL OR " + SHOWN + " = (:status = 'ACTIVE'))";
        Map<String, Object> params = new HashMap<>(); // the filter may be null
        params.put("status", status);
        params.put("today", today());
        long total = jdbc.sql("SELECT count(*) FROM announcements a" + where).params(params).query(Long.class).single();
        params.put("size", size);
        params.put("offset", (long) page * size);
        return new PageResult<>(jdbc.sql(ADMIN_SELECT + where + " ORDER BY (a.pinned AND " + SHOWN
                        + ") DESC, a.id DESC LIMIT :size OFFSET :offset")
                .params(params).query(AnnouncementService::adminView).list(), total, page, size);
    }

    @Transactional
    public AdminView pin(long id) {
        return setPinned(id, true);
    }

    @Transactional
    public AdminView unpin(long id) {
        return setPinned(id, false);
    }

    private AdminView setPinned(long id, boolean pinned) {
        AdminView before = lockShown(id);
        if (before.pinned() == pinned) {
            return before;
        }
        jdbc.sql("UPDATE announcements SET pinned = ? WHERE id = ?").params(pinned, id).update();
        audit.record(pinned ? "ANNOUNCEMENT_PIN" : "ANNOUNCEMENT_UNPIN", AuditTarget.announcement(id),
                Map.of("pinned", !pinned), Map.of("pinned", pinned), null);
        return view(id);
    }

    @Transactional
    public AdminView remove(long id) {
        lockShown(id);
        jdbc.sql("UPDATE announcements SET removed_by = ?, removed_at = ? WHERE id = ?")
                .params(CurrentUser.id(), Timestamp.from(clock.instant()), id).update();
        audit.record("ANNOUNCEMENT_REMOVE", AuditTarget.announcement(id), Map.of("status", "ACTIVE"),
                Map.of("status", "REMOVED"), null);
        return view(id);
    }

    private AdminView lockShown(long id) {
        jdbc.sql("SELECT id FROM announcements WHERE id = ? FOR UPDATE").param(id).query(Long.class).optional()
                .orElseThrow(BusinessException::notFound);
        AdminView view = view(id);
        if (!view.status().equals("ACTIVE")) {
            throw new BusinessException(HttpStatus.CONFLICT, "ANNOUNCEMENT_CLOSED", "Tin này đã gỡ hoặc hết hạn, hãy tải lại");
        }
        return view;
    }

    private static final String ADMIN_SELECT = """
            SELECT a.id, a.category, a.audience, a.title, a.body, a.pinned, a.created_at, a.expires_on, a.removed_at,
                   CASE WHEN a.removed_at IS NOT NULL THEN 'REMOVED' WHEN %s THEN 'ACTIVE' ELSE 'EXPIRED' END AS status,
                   coalesce(u.full_name, u.email) AS created_by,
                   ARRAY(SELECT bu.code FROM announcement_buildings x JOIN buildings bu ON bu.id = x.building_id
                         WHERE x.announcement_id = a.id ORDER BY bu.code) AS building_codes,
                   (SELECT count(*) FROM announcement_reads d WHERE d.announcement_id = a.id) AS read_count
            FROM announcements a JOIN users u ON u.id = a.created_by""".formatted(SHOWN);

    private AdminView view(long id) {
        return jdbc.sql(ADMIN_SELECT + " WHERE a.id = :id").param("id", id).param("today", today())
                .query(AnnouncementService::adminView).single();
    }

    private static AdminView adminView(ResultSet rs, int row) throws SQLException {
        Timestamp removed = rs.getTimestamp("removed_at");
        return new AdminView(rs.getLong("id"), rs.getString("category"), rs.getString("audience"),
                List.of((String[]) rs.getArray("building_codes").getArray()), rs.getString("title"), rs.getString("body"),
                rs.getBoolean("pinned"), rs.getString("status"), rs.getString("created_by"),
                rs.getTimestamp("created_at").toInstant(), rs.getObject("expires_on", LocalDate.class),
                removed == null ? null : removed.toInstant(), rs.getLong("read_count"));
    }

    // ---- student ----

    @Transactional(readOnly = true)
    public List<StudentView> listFor(long studentId) {
        return jdbc.sql("""
                        SELECT a.id, a.category, a.title, a.body, a.pinned, a.created_at,
                               EXISTS (SELECT 1 FROM announcement_reads d WHERE d.announcement_id = a.id AND d.student_id = s.id) AS read
                        FROM announcements a JOIN students s ON s.id = :student
                        WHERE %s AND %s ORDER BY a.pinned DESC, a.id DESC LIMIT %d""".formatted(SHOWN, AUDIENCE, STUDENT_LIMIT))
                .param("student", studentId).param("today", today()).query(StudentView.class).list();
    }

    @Transactional
    public void markRead(long studentId, long id) {
        boolean shown = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM announcements a JOIN students s ON s.id = :student
                                       WHERE a.id = :id AND %s AND %s)""".formatted(SHOWN, AUDIENCE))
                .param("student", studentId).param("id", id).param("today", today()).query(Boolean.class).single();
        if (!shown) {
            throw BusinessException.notFound();
        }
        jdbc.sql("INSERT INTO announcement_reads (announcement_id, student_id, read_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                .params(id, studentId, Timestamp.from(clock.instant())).update();
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
    }
}
