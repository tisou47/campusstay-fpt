package vn.edu.fpt.campusstay.maintenance;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.CreateRequest;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.EventView;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.MyAsset;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestDetail;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews.RequestView;
import vn.edu.fpt.campusstay.operations.FileStorage;
import vn.edu.fpt.campusstay.operations.InspectionService.Condition;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
                   COALESCE(s.full_name, 'Cán bộ KTX') AS reporter_name, m.created_at, m.resolved_at, m.confirm_by, m.asset_id,
                   'TS-' || lpad(m.asset_id::text, greatest(6, length(m.asset_id::text)), '0') AS asset_code, i.name AS asset_name,
                   'KP-' || lpad(m.check_run_id::text, greatest(6, length(m.check_run_id::text)), '0') AS check_run_code
            FROM maintenance_requests m JOIN rooms r ON r.id = m.room_id JOIN buildings bu ON bu.id = r.building_id
            LEFT JOIN students s ON s.id = m.reporter_student_id LEFT JOIN users u ON u.id = m.assignee_id
            LEFT JOIN room_assets a ON a.id = m.asset_id LEFT JOIN inspection_items i ON i.id = a.item_id""";

    /** What a student reads: who holds an OPEN ticket is staff business until someone takes it (5.3.4). */
    static final String STUDENT_SELECT = SELECT.replace("m.assignee_id, u.email AS assignee_email",
            "CASE WHEN m.status = 'OPEN' THEN NULL ELSE m.assignee_id END AS assignee_id,"
                    + " CASE WHEN m.status = 'OPEN' THEN NULL ELSE u.email END AS assignee_email");

    /** The student's current stay: the room they live in now. */
    record Living(long bookingId, long roomId, long bedSpaceId) {}

    /** The fields the rules read; {@code reporterStudentId} is null when a room check opened the ticket. */
    record Row(long id, long roomId, Long reporterStudentId, String status, boolean staffMayEnter, Long assigneeId, Long assetId) {}

    final JdbcClient jdbc;
    final Clock clock;
    final AuditService audit;
    final MaintenanceNotifier notifier;
    final SettingsService settings;
    private final FileStorage files;
    private final RoomAssetService assets;
    private final TicketQueue queue;

    public MaintenanceService(JdbcClient jdbc, Clock clock, AuditService audit, FileStorage files,
                              MaintenanceNotifier notifier, SettingsService settings, RoomAssetService assets, TicketQueue queue) {
        this.queue = queue;
        this.assets = assets;
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.files = files;
        this.notifier = notifier;
        this.settings = settings;
    }

    // ---- student ----

    @Transactional
    public RequestDetail create(long studentId, CreateRequest body) {
        Living living = living(studentId).orElseThrow(MaintenanceService::notLiving);
        if (body.assetId() != null && assets.ofBed(living.bedSpaceId()).stream().noneMatch(a -> a.id() == body.assetId())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "ASSET_NOT_YOURS", "Món này không thuộc giường hoặc phòng của bạn");
        }
        List<UUID> photoIds = body.photoIds() == null ? List.of() : body.photoIds();
        String[] paths = files.requireCapturedPhotos(photoIds, living.bookingId(), "MAINTENANCE");
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM maintenance_request_photos WHERE file_id::text = ANY (CAST(? AS text[])))")
                .param(paths).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PHOTO", "Ảnh đã thuộc phiếu sửa chữa khác",
                    Map.of("photoIds", photoIds));
        }
        long id = jdbc.sql("""
                        INSERT INTO maintenance_requests (room_id, booking_id, reporter_student_id, category, urgency,
                                                          description, staff_may_enter, created_at, asset_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(living.roomId(), living.bookingId(), studentId, body.category(), body.urgency(),
                        body.description().strip(), body.staffMayEnter(), Timestamp.from(clock.instant()), body.assetId())
                .query(Long.class).single();
        for (UUID photo : photoIds) {
            jdbc.sql("INSERT INTO maintenance_request_photos (request_id, file_id) VALUES (?, ?)").params(id, photo).update();
        }
        event(id, CurrentUser.id(), "CREATED", null);
        audit.record("MAINTENANCE_CREATED", AuditTarget.maintenance(id), null,
                Map.of("roomId", living.roomId(), "category", body.category(), "urgency", body.urgency()), null);
        return detailForStudent(studentId, id);
    }

    /** Empty when they do not live here now. */
    @Transactional(readOnly = true)
    public List<MyAsset> assets(long studentId) {
        return living(studentId).map(l -> assets.ofBed(l.bedSpaceId())).orElse(List.of()).stream()
                .map(a -> new MyAsset(a.id(), a.code(), a.itemName(), a.scope(), a.condition(), categoryOf(a.itemCode(), a.category())))
                .toList();
    }

    /** The ticket type an item suggests, from its group in the catalog. */
    private static String categoryOf(String itemCode, String itemCategory) {
        if (itemCode.equals("CURTAIN")) { // the catalog groups it with the appliances
            return "FURNITURE";
        }
        return switch (itemCategory) {
            case "Nội thất" -> "FURNITURE";
            case "Thiết bị", "Chiếu sáng" -> "ELECTRICAL";
            case "Phòng tắm" -> "PLUMBING";
            default -> "OTHER";
        };
    }

    @Transactional(readOnly = true)
    public List<RequestView> listForStudent(long studentId) {
        long roomId = living(studentId).map(Living::roomId).orElse(-1L);
        return jdbc.sql(STUDENT_SELECT + " WHERE m.reporter_student_id = ? OR m.room_id = ? ORDER BY m.id DESC")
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

    @Transactional
    public RequestDetail confirm(long studentId, long id) {
        requireReporterLiving(studentId, id);
        move(id, "CLOSED", List.of("RESOLVED"), "closed_at = ?", Timestamp.from(clock.instant()));
        event(id, CurrentUser.id(), "CONFIRMED", null);
        audit.record("MAINTENANCE_CLOSED", AuditTarget.maintenance(id), Map.of("status", "RESOLVED"),
                Map.of("status", "CLOSED"), null);
        return detailForStudent(studentId, id);
    }

    /**
     * Not fixed after all: back to whoever held it, the deadline gone (spec §4.2); to the queue instead when they no longer
     * work here (nhan-vien-theo-khu decision 5).
     */
    @Transactional
    public RequestDetail reopen(long studentId, long id, String reason) {
        Row row = requireReporterLiving(studentId, id);
        // A RESOLVED ticket's holder never changes, so the unlocked read is safe; their account is locked before the ticket.
        boolean holderWorks = row.assigneeId() == null || queue.lockWorking(row.assigneeId());
        move(id, "IN_PROGRESS", List.of("RESOLVED"), "resolved_at = NULL, confirm_by = NULL");
        event(id, CurrentUser.id(), "REOPENED", reason.strip());
        tellRegister(row(id), Condition.DAMAGED);
        audit.record("MAINTENANCE_REOPENED", AuditTarget.maintenance(id), Map.of("status", "RESOLVED"),
                Map.of("status", "IN_PROGRESS"), reason.strip());
        if (!holderWorks) {
            queue.backToQueue(id, "IN_PROGRESS", row.assigneeId());
        }
        return detailForStudent(studentId, id);
    }

    /** Closes every RESOLVED ticket past its deadline at {@code now}; returns how many. Runs again harmlessly. */
    @Transactional
    public int autoClose(Instant now) {
        List<Long> due = jdbc.sql("""
                        UPDATE maintenance_requests SET status = 'CLOSED', closed_at = ?
                        WHERE status = 'RESOLVED' AND confirm_by <= ? RETURNING id""")
                .params(Timestamp.from(now), Timestamp.from(now)).query(Long.class).list();
        for (long id : due) {
            event(id, null, "AUTO_CLOSED", null);
            audit.record("MAINTENANCE_CLOSED", AuditTarget.maintenance(id), Map.of("status", "RESOLVED"),
                    Map.of("status", "CLOSED"), "Quá hạn xác nhận");
            notifier.autoClosed(id);
        }
        return due.size();
    }

    /** The ticket as {@code studentId} may see it: 404 when it is neither theirs nor of the room they live in. */
    RequestDetail detailForStudent(long studentId, long id) {
        Row row = row(id);
        Optional<Living> living = living(studentId);
        boolean inRoom = living.isPresent() && living.get().roomId() == row.roomId();
        boolean reporter = Objects.equals(row.reporterStudentId(), studentId);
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
        return detail(row, actions, true);
    }

    /** The reporter, still living in the ticket's room; otherwise 404 / 403 NOT_REPORTER / 409 NOT_LIVING. */
    Row requireReporterLiving(long studentId, long id) {
        Row row = row(id);
        Optional<Living> living = living(studentId);
        boolean inRoom = living.isPresent() && living.get().roomId() == row.roomId();
        if (!Objects.equals(row.reporterStudentId(), studentId)) {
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

    // ---- room checks ----

    /** Still broken though a repair was called done: that ticket goes back to work. Otherwise a new one, if it has none. */
    @Transactional
    public void reopenOrOpenByStaff(long roomId, long assetId, long checkRunId, String note) {
        record Resolved(long id, Long assigneeId) {}
        List<Resolved> resolved = jdbc.sql("SELECT id, assignee_id FROM maintenance_requests WHERE asset_id = ? AND status = 'RESOLVED' ORDER BY id")
                .param(assetId).query(Resolved.class).list();
        for (Resolved r : resolved) {
            long id = r.id();
            // Already held when the caller went through lockResolved, which takes the holders before the tickets.
            boolean holderWorks = r.assigneeId() == null || queue.lockWorking(r.assigneeId());
            move(id, "IN_PROGRESS", List.of("RESOLVED"), "resolved_at = NULL, confirm_by = NULL");
            String why = "KP-%06d".formatted(checkRunId) + (note == null ? "" : ": " + note);
            event(id, CurrentUser.id(), "REOPENED", why);
            audit.record("MAINTENANCE_REOPENED", AuditTarget.maintenance(id), Map.of("status", "RESOLVED"), Map.of("status", "IN_PROGRESS"), why);
            if (!holderWorks) {
                queue.backToQueue(id, "IN_PROGRESS", r.assigneeId());
            }
        }
        if (resolved.isEmpty()) {
            openByStaff(roomId, assetId, checkRunId, note);
        }
    }

    /** Holders before tickets, tickets before things: the order an account lock and a repair take them in. */
    public void lockResolved(long roomId) {
        jdbc.sql("""
                        SELECT id FROM users WHERE id IN (SELECT assignee_id FROM maintenance_requests WHERE room_id = ? AND status = 'RESOLVED')
                        ORDER BY id FOR SHARE""").param(roomId).query(Long.class).list();
        jdbc.sql("SELECT id FROM maintenance_requests WHERE room_id = ? AND status = 'RESOLVED' ORDER BY id FOR UPDATE").param(roomId)
                .query(Long.class).list();
    }

    /**
     * A ticket for a broken or missing thing a room check found (spec 2026-12-23-kiem-tra-phong §4.4); null when the thing
     * already has one that is not closed. The caller holds the thing's register row, so two saves cannot both open one.
     */
    @Transactional
    public Long openByStaff(long roomId, long assetId, long checkRunId, String note) {
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM maintenance_requests WHERE asset_id = ? AND status = ANY (CAST(? AS text[])))")
                .params(assetId, NOT_CLOSED.toArray(String[]::new)).query(Boolean.class).single()) {
            return null;
        }
        String category = jdbc.sql("""
                        SELECT i.code, i.category FROM room_assets a JOIN inspection_items i ON i.id = a.item_id WHERE a.id = ?""")
                .param(assetId).query((rs, n) -> categoryOf(rs.getString("code"), rs.getString("category"))).single();
        long id = jdbc.sql("""
                        INSERT INTO maintenance_requests (room_id, category, urgency, description, staff_may_enter, created_at,
                                                          asset_id, check_run_id)
                        SELECT :room, :category, 'NORMAL', 'KP-' || lpad(:run::text, greatest(6, length(:run::text)), '0') || ' · ' || i.name
                                   || COALESCE(' (' || bs.label || ')', '') || COALESCE(': ' || CAST(:note AS text), ''),
                               FALSE, :now, a.id, :run
                        FROM room_assets a JOIN inspection_items i ON i.id = a.item_id LEFT JOIN bed_spaces bs ON bs.id = a.bed_space_id
                        WHERE a.id = :asset RETURNING id""")
                .param("room", roomId).param("category", category).param("run", checkRunId).param("note", note).param("asset", assetId)
                .param("now", Timestamp.from(clock.instant())).query(Long.class).single();
        event(id, CurrentUser.id(), "CREATED", null);
        audit.record("MAINTENANCE_CREATED", AuditTarget.maintenance(id), null, Map.of("roomId", roomId, "checkRunId", checkRunId), null);
        return id;
    }

    // ---- staff ----

    public record Assignee(long id, String email) {}

    private static final List<String> NOT_CLOSED = List.of("OPEN", "IN_PROGRESS", "RESOLVED");

    @Transactional(readOnly = true)
    public PageResult<RequestView> list(Long buildingId, String status, String category, String urgency, boolean mine,
                                        boolean myBuildings, int page, int size) {
        requireStaff();
        Long me = mine ? CurrentUser.id() : null;
        // Nobody's buildings: no filter (decision 8).
        Long[] buildings = myBuildings ? jdbc.sql("SELECT building_id FROM staff_buildings WHERE user_id = ?").param(CurrentUser.id())
                .query(Long.class).list().toArray(Long[]::new) : new Long[0];
        String where = " WHERE (CAST(? AS bigint) IS NULL OR bu.id = ?)"
                + " AND (cardinality(CAST(? AS bigint[])) = 0 OR bu.id = ANY (CAST(? AS bigint[])))"
                + " AND (CAST(? AS bigint) IS NULL OR m.assignee_id = ?)"
                + " AND (CASE WHEN CAST(? AS text) IS NULL THEN m.status = ANY (CAST(? AS text[])) ELSE m.status = ? END)"
                + " AND (CAST(? AS text) IS NULL OR m.category = ?) AND (CAST(? AS text) IS NULL OR m.urgency = ?)";
        // Mine and no status: what the dashboard counts, the tickets still to fix.
        List<String> unfiltered = mine ? List.of("OPEN", "IN_PROGRESS") : NOT_CLOSED;
        Object[] params = {buildingId, buildingId, buildings, buildings, me, me, status, unfiltered.toArray(String[]::new), status, category, category,
                urgency, urgency};
        long total = jdbc.sql("SELECT count(*) FROM (" + SELECT + where + ") x").params(params).query(Long.class).single();
        List<Object> pageParams = new ArrayList<>(Arrays.asList(params)); // filters may be null
        pageParams.add(size);
        pageParams.add((long) page * size);
        List<RequestView> items = jdbc.sql(SELECT + where
                        + " ORDER BY m.urgency = 'URGENT' DESC, m.created_at, m.id LIMIT ? OFFSET ?")
                .params(pageParams).query(RequestView.class).list();
        return new PageResult<>(items, total, page, size);
    }

    @Transactional(readOnly = true)
    public RequestDetail getForStaff(long id) {
        requireStaff();
        return detailForStaff(id);
    }

    @Transactional
    public RequestDetail take(long id) {
        requireStaff();
        // The account before the ticket, as an account lock takes them; locked meanwhile: refused, not held by a locked account.
        if (!queue.lockWorking(CurrentUser.id())) {
            throw forbidden();
        }
        row(id);
        move(id, "IN_PROGRESS", List.of("OPEN"), "assignee_id = ?", CurrentUser.id());
        event(id, CurrentUser.id(), "TAKEN", null);
        audit.record("MAINTENANCE_TAKEN", AuditTarget.maintenance(id), Map.of("status", "OPEN"),
                Map.of("status", "IN_PROGRESS", "assigneeId", CurrentUser.id()), null);
        notifier.taken(id);
        return detailForStaff(id);
    }

    @Transactional
    public RequestDetail assign(long id, long assigneeId) {
        requireManager();
        // The account before the ticket: a lock that commits first is seen, one that waits finds the ticket to release.
        String email = queue.lockHolder(assigneeId)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ASSIGNEE",
                        "Chỉ giao được cho cán bộ hoặc quản lý KTX đang hoạt động"));
        Row before = lockRow(id);
        if ("IN_PROGRESS".equals(before.status()) && Objects.equals(before.assigneeId(), assigneeId)) {
            return detailForStaff(id);
        }
        move(id, "IN_PROGRESS", List.of("OPEN", "IN_PROGRESS"), "assignee_id = ?", assigneeId);
        event(id, CurrentUser.id(), "ASSIGNED", email);
        Map<String, Object> was = new HashMap<>();
        was.put("status", before.status());
        was.put("assigneeId", before.assigneeId());
        audit.record("MAINTENANCE_ASSIGNED", AuditTarget.maintenance(id), was,
                Map.of("status", "IN_PROGRESS", "assigneeId", assigneeId), null);
        notifier.taken(id);
        return detailForStaff(id);
    }

    @Transactional
    public RequestDetail note(long id, String note) {
        requireStaff();
        if (!NOT_CLOSED.contains(lockRow(id).status())) {
            throw invalidState();
        }
        event(id, CurrentUser.id(), "NOTE", note.strip());
        return detailForStaff(id);
    }

    @Transactional
    public RequestDetail resolve(long id, String note) {
        requireStaff();
        // Locked first: a reassignment that commits meanwhile must be seen before the holder check.
        Row row = lockRow(id);
        requireHolder(row);
        Instant now = clock.instant();
        if (row.reporterStudentId() == null) { // nobody to confirm it
            move(id, "CLOSED", List.of("IN_PROGRESS"), "resolved_at = ?, closed_at = ?", Timestamp.from(now), Timestamp.from(now));
            event(id, CurrentUser.id(), "RESOLVED", note.strip());
            tellRegister(row, Condition.OK);
            audit.record("MAINTENANCE_RESOLVED", AuditTarget.maintenance(id), Map.of("status", "IN_PROGRESS"),
                    Map.of("status", "CLOSED"), null);
            return detailForStaff(id);
        }
        Instant confirmBy = now.plus(Duration.ofDays(settings.getInt(SettingKey.MAINTENANCE_CONFIRM_DAYS)));
        move(id, "RESOLVED", List.of("IN_PROGRESS"), "resolved_at = ?, confirm_by = ?", Timestamp.from(now), Timestamp.from(confirmBy));
        event(id, CurrentUser.id(), "RESOLVED", note.strip());
        tellRegister(row, Condition.OK);
        audit.record("MAINTENANCE_RESOLVED", AuditTarget.maintenance(id), Map.of("status", "IN_PROGRESS"),
                Map.of("status", "RESOLVED", "confirmBy", confirmBy.toString()), null);
        notifier.resolved(id);
        return detailForStaff(id);
    }

    /** Seen on the spot: the thing the ticket names is broken, and the register now says so (BR-TS-05). */
    @Transactional
    public RequestDetail confirmDamage(long id) {
        requireStaff();
        Row row = lockRow(id);
        requireHolder(row);
        if (!canConfirmDamage(row, assetCondition(row, true))) {
            throw invalidState();
        }
        event(id, CurrentUser.id(), "DAMAGE_CONFIRMED", null);
        tellRegister(row, Condition.DAMAGED);
        audit.record("MAINTENANCE_DAMAGE_CONFIRMED", AuditTarget.maintenance(id), null, Map.of("assetId", row.assetId()), null);
        return detailForStaff(id);
    }

    /** Seen on the spot: nothing is broken. The ticket ends and the register stays as it is (BR-TS-05). */
    @Transactional
    public RequestDetail notDamaged(long id, String reason) {
        requireStaff();
        Row row = lockRow(id);
        requireHolder(row);
        if (!canSayNotDamaged(row, assetCondition(row, true))) {
            throw invalidState();
        }
        move(id, "CANCELLED", List.of("IN_PROGRESS"), "cancel_reason = ?, closed_at = ?", reason.strip(), Timestamp.from(clock.instant()));
        event(id, CurrentUser.id(), "NOT_DAMAGED", reason.strip());
        audit.record("MAINTENANCE_CANCELLED", AuditTarget.maintenance(id), Map.of("status", row.status()),
                Map.of("status", "CANCELLED"), reason.strip());
        notifier.cancelled(id);
        return detailForStaff(id);
    }

    private static boolean canConfirmDamage(Row row, String condition) {
        return "IN_PROGRESS".equals(row.status()) && Condition.OK.name().equals(condition);
    }

    /** Not once the register says it is broken or gone: the ticket and the register would contradict each other. */
    private static boolean canSayNotDamaged(Row row, String condition) {
        return "IN_PROGRESS".equals(row.status()) && (condition == null || Condition.OK.name().equals(condition));
    }

    /** What the register says of the ticket's thing; null when it names none, or one no longer in the room. */
    private String assetCondition(Row row, boolean lock) {
        return row.assetId() == null ? null
                : jdbc.sql("SELECT condition FROM room_assets WHERE id = ? AND removed_at IS NULL" + (lock ? " FOR UPDATE" : ""))
                        .param(row.assetId()).query(String.class).optional().orElse(null);
    }

    private static void requireHolder(Row row) {
        if (!manager() && !Objects.equals(row.assigneeId(), CurrentUser.id())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "NOT_ASSIGNEE", "Chỉ người đang giữ phiếu hoặc quản lý mới làm được thao tác này");
        }
    }

    @Transactional
    public RequestDetail cancelByManager(long id, String reason) {
        requireManager();
        Row before = row(id);
        move(id, "CANCELLED", NOT_CLOSED, "cancel_reason = ?, closed_at = ?", reason.strip(), Timestamp.from(clock.instant()));
        event(id, CurrentUser.id(), "CANCELLED", reason.strip());
        audit.record("MAINTENANCE_CANCELLED", AuditTarget.maintenance(id), Map.of("status", before.status()),
                Map.of("status", "CANCELLED"), reason.strip());
        notifier.cancelled(id);
        return detailForStaff(id);
    }

    @Transactional(readOnly = true)
    public List<Assignee> assignees() {
        requireManager();
        return jdbc.sql("""
                        SELECT id, email FROM users
                        WHERE enabled AND student_id IS NULL AND roles && ARRAY['DORM_STAFF', 'DORM_MANAGER']::text[]
                        ORDER BY email""")
                .query(Assignee.class).list();
    }

    RequestDetail detailForStaff(long id) {
        Row row = row(id);
        boolean manager = manager();
        boolean holder = Objects.equals(row.assigneeId(), CurrentUser.id());
        List<String> actions = new ArrayList<>();
        switch (row.status()) {
            case "OPEN" -> {
                actions.addAll(List.of("TAKE", "NOTE"));
                if (manager) {
                    actions.addAll(List.of("ASSIGN", "CANCEL"));
                }
            }
            case "IN_PROGRESS" -> {
                actions.add("NOTE");
                if (holder || manager) {
                    actions.add("RESOLVE");
                    String condition = assetCondition(row, false);
                    if (canConfirmDamage(row, condition)) {
                        actions.add("CONFIRM_DAMAGE");
                    }
                    if (canSayNotDamaged(row, condition)) {
                        actions.add("NOT_DAMAGED");
                    }
                }
                if (manager) {
                    actions.addAll(List.of("ASSIGN", "CANCEL"));
                }
            }
            case "RESOLVED" -> {
                actions.add("NOTE");
                if (manager) {
                    actions.add("CANCEL");
                }
            }
            default -> { }
        }
        return detail(row, actions, false);
    }

    private static boolean manager() {
        return CurrentUser.hasRole(Role.DORM_MANAGER) || CurrentUser.hasRole(Role.SUPER_ADMIN);
    }

    private static void requireStaff() {
        if (!manager() && !CurrentUser.hasRole(Role.DORM_STAFF)) {
            throw forbidden();
        }
    }

    private static void requireManager() {
        if (!manager()) {
            throw forbidden();
        }
    }

    private static BusinessException forbidden() {
        return new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này");
    }

    // ---- shared ----

    Row lockRow(long id) {
        return jdbc.sql("""
                        SELECT id, room_id, reporter_student_id, status, staff_may_enter, assignee_id, asset_id
                        FROM maintenance_requests WHERE id = ? FOR UPDATE""")
                .param(id).query(Row.class).optional().orElseThrow(BusinessException::notFound);
    }

    static BusinessException invalidState() {
        return new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Phiếu không còn ở trạng thái cho phép thao tác này");
    }

    /** The ticket's thing, when it names one still in the room, is now {@code condition} (spec 2026-12-22-tai-san-phong §4.2). */
    private void tellRegister(Row row, Condition condition) {
        if (row.assetId() != null) {
            assets.change(row.assetId(), condition, "MAINTENANCE", row.id(), null);
        }
    }

    Optional<Living> living(long studentId) {
        return jdbc.sql("""
                        SELECT bk.id AS booking_id, bs.room_id, bs.id AS bed_space_id FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                        WHERE bk.student_id = ? AND bk.status IN ('CHECKED_IN', 'OVERSTAY') ORDER BY bk.id DESC LIMIT 1""")
                .param(studentId).query(Living.class).optional();
    }

    Row row(long id) {
        return jdbc.sql("""
                        SELECT id, room_id, reporter_student_id, status, staff_may_enter, assignee_id, asset_id
                        FROM maintenance_requests WHERE id = ?""")
                .param(id).query(Row.class).optional().orElseThrow(BusinessException::notFound);
    }

    RequestDetail detail(Row row, List<String> actions, boolean student) {
        RequestView view = jdbc.sql((student ? STUDENT_SELECT : SELECT) + " WHERE m.id = ?").param(row.id()).query(RequestView.class).single();
        List<String> photos = jdbc.sql("SELECT file_id::text FROM maintenance_request_photos WHERE request_id = ? ORDER BY file_id")
                .param(row.id()).query(String.class).list();
        List<EventView> events = jdbc.sql("""
                        SELECT e.at, COALESCE(s.full_name, u.email, 'Hệ thống') AS actor_label, e.kind, e.note
                        FROM maintenance_request_events e LEFT JOIN users u ON u.id = e.actor_id
                        LEFT JOIN students s ON s.id = u.student_id
                        WHERE e.request_id = ? AND NOT (? AND (e.kind IN ('AUTO_ASSIGNED', 'RELEASED') OR (? AND e.kind = 'ASSIGNED'))) ORDER BY e.id""")
                .params(row.id(), student, "OPEN".equals(row.status())).query(EventView.class).list();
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
            throw invalidState();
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
