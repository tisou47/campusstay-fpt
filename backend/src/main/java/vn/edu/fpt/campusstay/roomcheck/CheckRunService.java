package vn.edu.fpt.campusstay.roomcheck;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.asset.AssetViews.AssetView;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.maintenance.MaintenanceService;
import vn.edu.fpt.campusstay.operations.FileStorage;
import vn.edu.fpt.campusstay.operations.InspectionService.Condition;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.Finding;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.Line;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RoomForm;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RoomLine;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RunDetail;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RunStatus;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.RunView;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.SaveRequest;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.Submitted;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * One run: its rooms are checked against the register, then the result is handed in (spec 2026-12-23-kiem-tra-phong §4.3).
 * Locks: run → room → the run's room → the register's rows by id.
 */
@Service
public class CheckRunService {

    /** The follow-up run's days, today included. */
    private static final int FOLLOW_UP_DAYS = 3;
    private static final String BROKEN = "(SELECT count(*) FROM jsonb_array_elements(x.items) e WHERE e ->> 'condition' <> 'OK')";
    private static final String RUN = "SELECT cr.id, " + CheckScheduleService.RUN_CODE + """
             AS code, s.id AS schedule_id, s.name AS schedule_name, bu.code AS building_code, cr.starts_on, cr.due_on, cr.status,
            cr.status = 'OPEN' AND cr.due_on < :today AS overdue,
            'KP-' || lpad(cr.follow_up_of::text, greatest(6, length(cr.follow_up_of::text)), '0') AS follow_up_of_code,
            t.rooms, t.done, t.unreachable, t.broken
            FROM check_runs cr JOIN check_schedules s ON s.id = cr.schedule_id JOIN buildings bu ON bu.id = s.building_id
            CROSS JOIN LATERAL (SELECT count(*) AS rooms, count(*) FILTER (WHERE x.status = 'DONE') AS done,
                count(*) FILTER (WHERE x.status = 'UNREACHABLE') AS unreachable, coalesce(sum(""" + BROKEN + """
            ), 0) AS broken FROM check_run_rooms x WHERE x.run_id = cr.id) t
            """;
    private static final String ROOM = "SELECT x.room_id, bu.code || '-' || r.room_number AS room_label, r.floor, x.status, " + BROKEN + """
             AS broken, x.checked_at, u.email AS checked_by
            FROM check_run_rooms x JOIN rooms r ON r.id = x.room_id JOIN buildings bu ON bu.id = r.building_id
            LEFT JOIN users u ON u.id = x.checked_by WHERE x.run_id = ?""";

    private record RunRow(long id, long scheduleId, String status, Long followUpOf) {}

    private record RoomRow(long id, String status, String items, String note, Instant checkedAt) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final JsonMapper json;
    private final AuditService audit;
    private final RoomAssetService assets;
    private final MaintenanceService maintenance;
    private final FileStorage files;
    private final CheckScheduleService schedules;

    CheckRunService(JdbcClient jdbc, Clock clock, JsonMapper json, AuditService audit, RoomAssetService assets,
                    MaintenanceService maintenance, FileStorage files, CheckScheduleService schedules) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.json = json;
        this.audit = audit;
        this.assets = assets;
        this.maintenance = maintenance;
        this.files = files;
        this.schedules = schedules;
    }

    // ---------------------------------------------------------------- reading

    @Transactional(readOnly = true)
    public PageResult<RunView> list(Long buildingId, RunStatus status, int page, int size) {
        Map<String, Object> params = new HashMap<>();
        String where = " WHERE TRUE";
        if (buildingId != null) {
            where += " AND s.building_id = :building";
            params.put("building", buildingId);
        }
        if (status != null) {
            where += " AND cr.status = :status";
            params.put("status", status.name());
        }
        long total = jdbc.sql("SELECT count(*) FROM check_runs cr JOIN check_schedules s ON s.id = cr.schedule_id" + where)
                .params(params).query(Long.class).single();
        List<RunView> items = jdbc.sql(RUN + where + " ORDER BY cr.status, cr.id DESC LIMIT :size OFFSET :offset").params(params)
                .param("today", schedules.today()).param("size", size).param("offset", (long) page * size).query(RunView.class).list();
        return new PageResult<>(items, total, page, size);
    }

    @Transactional(readOnly = true)
    public RunDetail get(long runId) {
        return new RunDetail(view(runId), jdbc.sql(ROOM + " ORDER BY r.floor, length(r.room_number), r.room_number").param(runId)
                .query(RoomLine.class).list());
    }

    @Transactional(readOnly = true)
    public RoomForm room(long runId, long roomId) {
        return form(run(runId, ""), roomId);
    }

    // ---------------------------------------------------------------- checking

    /** Takes effect at once: the register, and a ticket for every broken or missing thing that has none. */
    @Transactional
    public RoomForm save(long runId, long roomId, SaveRequest body) {
        RunRow run = openRun(runId);
        RoomRow room = lockRoom(runId, roomId);
        maintenance.lockResolved(roomId);
        List<AssetView> now = assets.lockRoom(roomId);
        Map<Long, Finding> found = new HashMap<>();
        body.items().forEach(f -> found.put(f.assetId(), f));
        if (found.size() != now.size() || body.items().size() != now.size() || now.stream().anyMatch(a -> !found.containsKey(a.id())
                || !found.get(a.id()).before().name().equals(a.condition()))) {
            throw new BusinessException(HttpStatus.CONFLICT, "ASSETS_CHANGED", "Sổ tài sản của phòng vừa đổi, hãy tải lại");
        }
        if (!Objects.equals(room.checkedAt(), body.checkedAt())) {
            throw new BusinessException(HttpStatus.CONFLICT, "ROOM_CHANGED", "Phòng này vừa được người khác lưu, hãy xem lại rồi lưu");
        }
        for (AssetView a : now) {
            Finding f = found.get(a.id());
            if (f.condition() != f.before() && f.condition() != Condition.OK && text(f.note()) == null) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOTE_REQUIRED",
                        "Hãy ghi chú cho món hỏng hoặc mất: " + a.itemName(), Map.of("assetId", a.id()));
            }
        }
        List<UUID> photos = body.photoIds() == null ? List.of() : body.photoIds();
        files.requireCheckPhotos(photos, room.id());

        List<String> changed = new ArrayList<>();
        for (AssetView a : now) {
            Finding f = found.get(a.id());
            if (assets.change(a.id(), f.condition(), "CHECK", runId, text(f.note()))) {
                changed.add(a.code() + ": " + f.before() + " → " + f.condition());
            }
            if (f.condition() != Condition.OK) {
                maintenance.reopenOrOpenByStaff(roomId, a.id(), runId, text(f.note()));
            }
        }
        Map<Long, Condition> first = saved(room).stream().collect(Collectors.toMap(Line::assetId, Line::before));
        Map<Long, Long> tickets = tickets(roomId);
        List<Line> lines = now.stream().map(a -> {
            Finding f = found.get(a.id());
            return line(a, first.getOrDefault(a.id(), f.before()), f.condition(), text(f.note()), tickets.get(a.id()));
        }).toList();
        jdbc.sql("DELETE FROM check_run_photos WHERE run_room_id = ?").param(room.id()).update();
        photos.forEach(p -> jdbc.sql("INSERT INTO check_run_photos (run_room_id, file_id) VALUES (?, ?)").params(room.id(), p).update());
        jdbc.sql("UPDATE check_run_rooms SET status = 'DONE', items = CAST(? AS jsonb), note = ?, checked_at = ?, checked_by = ? WHERE id = ?")
                .params(json.writeValueAsString(lines), text(body.note()), now(), CurrentUser.id(), room.id()).update();
        audit.record("CHECK_ROOM_SAVE", AuditTarget.checkRun(runId), null,
                Map.of("roomId", roomId, "status", "DONE", "changed", changed, "photos", photos.size()), null);
        return form(run, roomId);
    }

    @Transactional
    public RoomForm unreachable(long runId, long roomId) {
        RunRow run = openRun(runId);
        RoomRow room = lockRoom(runId, roomId);
        if (room.status().equals("DONE")) {
            throw CheckScheduleService.invalidState();
        }
        jdbc.sql("UPDATE check_run_rooms SET status = 'UNREACHABLE', checked_at = ?, checked_by = ? WHERE id = ?")
                .params(now(), CurrentUser.id(), room.id()).update();
        audit.record("CHECK_ROOM_SAVE", AuditTarget.checkRun(runId), null, Map.of("roomId", roomId, "status", "UNREACHABLE"), null);
        return form(run, roomId);
    }

    /** Closes the run. The rooms left go into one follow-up run, unless this already is one. */
    @Transactional
    public Submitted submit(long runId, boolean confirmed) {
        RunRow run = run(runId, " FOR UPDATE");
        requireOpen(run);
        RunView view = view(runId);
        int left = view.rooms() - view.done();
        if (left > 0 && !confirmed) {
            throw new BusinessException(HttpStatus.CONFLICT, "ROOMS_LEFT", "Còn " + left + " phòng chưa kiểm được",
                    Map.of("pending", left - view.unreachable(), "unreachable", view.unreachable()));
        }
        jdbc.sql("UPDATE check_runs SET status = 'SUBMITTED', submitted_at = ?, submitted_by = ? WHERE id = ?")
                .params(now(), CurrentUser.id(), runId).update();
        Long followUp = null;
        if (left > 0 && run.followUpOf() == null) {
            List<Long> rooms = jdbc.sql("SELECT room_id FROM check_run_rooms WHERE run_id = ? AND status <> 'DONE' ORDER BY room_id")
                    .param(runId).query(Long.class).list();
            LocalDate today = schedules.today();
            LocalDate due = today.plusDays(FOLLOW_UP_DAYS - 1);
            followUp = schedules.insertRun(run.scheduleId(), today, due, runId, rooms);
            schedules.tell(rooms, today, due);
        }
        Map<String, Object> after = new HashMap<>(Map.of("status", "SUBMITTED", "done", view.done(), "left", left));
        after.put("followUpId", followUp);
        audit.record("CHECK_RUN_SUBMIT", AuditTarget.checkRun(runId), Map.of("status", "OPEN"), after, null);
        return new Submitted(view(runId), followUp);
    }

    // ---------------------------------------------------------------- helpers

    private RoomForm form(RunRow run, long roomId) {
        RoomLine line = jdbc.sql(ROOM + " AND x.room_id = ?").params(run.id(), roomId).query(RoomLine.class).optional()
                .orElseThrow(BusinessException::notFound);
        RoomRow row = roomRow(run.id(), roomId, "");
        List<Line> lines = saved(row);
        if (run.status().equals("OPEN")) {
            Map<Long, Line> before = lines.stream().collect(Collectors.toMap(Line::assetId, Function.identity()));
            Map<Long, Long> tickets = tickets(roomId);
            lines = assets.ofRoom(roomId).stream().map(a -> {
                Condition now = Condition.valueOf(a.condition());
                Line old = before.get(a.id());
                return line(a, now, now, old != null && old.condition() == now ? old.note() : null, tickets.get(a.id()));
            }).toList();
        }
        List<String> photos = jdbc.sql("SELECT file_id::text FROM check_run_photos WHERE run_room_id = ? ORDER BY file_id").param(row.id())
                .query(String.class).list();
        return new RoomForm(line, lines, row.note(), photos);
    }

    private static Line line(AssetView a, Condition before, Condition condition, String note, Long ticket) {
        return new Line(a.id(), a.code(), a.itemName(), a.bedLabel(), before, condition, note, ticket,
                ticket == null ? null : "SC-%06d".formatted(ticket));
    }

    /** The newest ticket not closed yet of each thing, by thing; one waiting for the student's word counts. */
    private Map<Long, Long> tickets(long roomId) {
        record Ticket(long assetId, long id) {}
        return jdbc.sql("""
                        SELECT asset_id, max(id) AS id FROM maintenance_requests
                        WHERE room_id = ? AND asset_id IS NOT NULL AND status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED') GROUP BY asset_id""")
                .param(roomId).query(Ticket.class).stream().collect(Collectors.toMap(Ticket::assetId, Ticket::id));
    }

    private List<Line> saved(RoomRow room) {
        return List.of(json.readValue(room.items(), Line[].class));
    }

    private RunView view(long runId) {
        return jdbc.sql(RUN + " WHERE cr.id = :id").param("today", schedules.today()).param("id", runId).query(RunView.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    /** SHARE: rooms are saved side by side, but not while the run is being handed in. */
    private RunRow openRun(long runId) {
        RunRow run = run(runId, " FOR SHARE");
        requireOpen(run);
        return run;
    }

    private static void requireOpen(RunRow run) {
        if (!run.status().equals("OPEN")) {
            throw new BusinessException(HttpStatus.CONFLICT, "RUN_SUBMITTED", "Đợt kiểm đã gửi kết quả");
        }
    }

    private RunRow run(long runId, String lock) {
        return jdbc.sql("SELECT id, schedule_id, status, follow_up_of FROM check_runs WHERE id = ?" + lock).param(runId)
                .query(RunRow.class).optional().orElseThrow(BusinessException::notFound);
    }

    private RoomRow lockRoom(long runId, long roomId) {
        jdbc.sql("SELECT id FROM rooms WHERE id = ? FOR KEY SHARE").param(roomId).query(Long.class).optional();
        return roomRow(runId, roomId, " FOR UPDATE");
    }

    private RoomRow roomRow(long runId, long roomId, String lock) {
        return jdbc.sql("SELECT id, status, items::text AS items, note, checked_at FROM check_run_rooms WHERE run_id = ? AND room_id = ?" + lock)
                .params(runId, roomId).query(RoomRow.class).optional().orElseThrow(BusinessException::notFound);
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
