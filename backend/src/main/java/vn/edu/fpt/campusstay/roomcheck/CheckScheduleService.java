package vn.edu.fpt.campusstay.roomcheck;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.roomcheck.CheckDates.TermDates;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.Repeat;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.ScheduleRequest;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.ScheduleView;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Schedules, the runs they open, and the notice to the students living there (spec 2026-12-23-kiem-tra-phong §4.2). */
@Service
public class CheckScheduleService {

    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final String RUN_CODE = "'KP-' || lpad(cr.id::text, greatest(6, length(cr.id::text)), '0')";
    private static final String LIVING = """
            EXISTS (SELECT 1 FROM bookings k JOIN bed_spaces b ON b.id = k.bed_space_id
                    WHERE b.room_id = r.id AND k.status IN ('CHECKED_IN', 'OVERSTAY'))""";
    private static final String SELECT = "SELECT s.id, s.name, s.building_id, bu.code AS building_code, s.scope, s.repeat, s.first_on, s.next_on,"
            + " s.days, s.status, cr.id AS open_run_id, " + RUN_CODE + """
             AS open_run_code
            FROM check_schedules s JOIN buildings bu ON bu.id = s.building_id
            LEFT JOIN check_runs cr ON cr.schedule_id = s.id AND cr.status = 'OPEN' AND cr.follow_up_of IS NULL
            """;

    record Row(long id, String name, long buildingId, String scope, Repeat repeat, LocalDate firstOn, LocalDate nextOn, int days,
               String status, LocalDate notifiedOn) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final NotificationService notifications;

    CheckScheduleService(JdbcClient jdbc, Clock clock, AuditService audit, NotificationService notifications) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.notifications = notifications;
    }

    // ---------------------------------------------------------------- the manager

    @Transactional(readOnly = true)
    public List<ScheduleView> list() {
        return jdbc.sql(SELECT + " ORDER BY s.status, s.next_on NULLS LAST, s.id DESC").query(ScheduleView.class).list();
    }

    @Transactional
    public ScheduleView create(ScheduleRequest r) {
        if (r.buildingId() == null) {
            throw invalid("Hãy chọn tòa");
        }
        jdbc.sql("SELECT id FROM buildings WHERE id = ?").param(r.buildingId()).query(Long.class).optional().orElseThrow(BusinessException::notFound);
        requireStart(r.startOn(), r.repeat());
        long id = jdbc.sql("""
                        INSERT INTO check_schedules (name, building_id, scope, repeat, first_on, next_on, days, created_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(name(r), r.buildingId(), r.scope().name(), r.repeat().name(), r.startOn(), r.startOn(), r.days(),
                        CurrentUser.id(), now()).query(Long.class).single();
        audit.record("CHECK_SCHEDULE_CREATE", AuditTarget.checkSchedule(id), null, values(lock(id)), null);
        return saved(id);
    }

    /** Everything but the building. The dates stay as they are unless the first one or the rhythm changes. */
    @Transactional
    public ScheduleView update(long id, ScheduleRequest r) {
        Row before = lock(id);
        if (before.status().equals("DONE")) {
            throw invalidState();
        }
        // Other rooms or other days than announced: tell the students again.
        jdbc.sql("""
                        UPDATE check_schedules SET notified_on = CASE WHEN scope = :scope AND days = :days THEN notified_on END,
                                                   name = :name, scope = :scope, days = :days WHERE id = :id""")
                .param("name", name(r)).param("scope", r.scope().name()).param("days", r.days()).param("id", id).update();
        if (!r.startOn().equals(before.firstOn()) || r.repeat() != before.repeat()) {
            requireStart(r.startOn(), r.repeat());
            jdbc.sql("UPDATE check_schedules SET repeat = ?, first_on = ?, next_on = ? WHERE id = ?")
                    .params(r.repeat().name(), r.startOn(), r.startOn(), id).update();
        }
        return changed(before);
    }

    @Transactional
    public ScheduleView pause(long id) {
        Row before = lock(id);
        if (!before.status().equals("ACTIVE")) {
            throw invalidState();
        }
        jdbc.sql("UPDATE check_schedules SET status = 'PAUSED' WHERE id = ?").param(id).update();
        return changed(before);
    }

    /** A schedule whose day went by while it was paused needs a new one; one waiting for the next term does not. */
    @Transactional
    public ScheduleView resume(long id, LocalDate startOn) {
        Row before = lock(id);
        if (!before.status().equals("PAUSED")) {
            throw invalidState();
        }
        if (startOn != null) {
            requireStart(startOn, before.repeat());
            jdbc.sql("UPDATE check_schedules SET first_on = ?, next_on = ? WHERE id = ?").params(startOn, startOn, id).update();
        } else if (before.nextOn() != null && !before.nextOn().isAfter(today())) {
            throw invalid("Ngày mở đợt đã qua, hãy chọn ngày bắt đầu mới");
        }
        jdbc.sql("UPDATE check_schedules SET status = 'ACTIVE' WHERE id = ?").param(id).update();
        return changed(before);
    }

    private ScheduleView changed(Row before) {
        audit.record("CHECK_SCHEDULE_UPDATE", AuditTarget.checkSchedule(before.id()), values(before), values(lock(before.id())), null);
        return saved(before.id());
    }

    /** Today's jobs may have run already: a schedule saved for tomorrow tells the students now. */
    private ScheduleView saved(long id) {
        remind(lock(id));
        return jdbc.sql(SELECT + " WHERE s.id = ?").param(id).query(ScheduleView.class).single();
    }

    // ---------------------------------------------------------------- the daily job

    /** Called for each day up to today; a missed day opens its run today, with the full number of days to do it. */
    @Transactional
    public List<String> runDay(LocalDate day) {
        List<String> report = new ArrayList<>();
        LocalDate today = today();
        List<Row> active = jdbc.sql("SELECT * FROM check_schedules WHERE status = 'ACTIVE' ORDER BY id FOR UPDATE").query(Row.class).list();
        int told = 0;
        for (Row s : active) {
            if (s.nextOn() == null) {
                setNext(s, today);
            } else if (!s.nextOn().isAfter(day)) {
                boolean waits = s.repeat() == Repeat.ONCE && hasOpenRun(s.id());
                report.add(open(s, today));
                if (!waits) {
                    setNext(s, today);
                }
            }
            if (day.equals(today)) {
                told += remind(lock(s.id()));
            }
        }
        if (told > 0) {
            report.add(told + " sinh viên được báo trước về đợt kiểm phòng");
        }
        return report;
    }

    private String open(Row s, LocalDate today) {
        if (hasOpenRun(s.id())) {
            return s.name() + ": đợt trước chưa gửi kết quả nên " + (s.repeat() == Repeat.ONCE ? "lùi" : "bỏ") + " lượt " + DAY.format(s.nextOn());
        }
        List<Long> rooms = rooms(s);
        if (rooms.isEmpty()) {
            return s.name() + ": không có phòng nào phù hợp nên không mở đợt";
        }
        LocalDate due = today.plusDays(s.days() - 1);
        long run = insertRun(s.id(), today, due, null, rooms);
        if (!Objects.equals(s.notifiedOn(), s.nextOn()) || !s.nextOn().equals(today)) {
            tell(rooms, today, due);
        }
        return "Mở đợt kiểm %s (%s): %d phòng".formatted("KP-%06d".formatted(run), s.name(), rooms.size());
    }

    private void setNext(Row s, LocalDate today) {
        LocalDate next = CheckDates.next(s.repeat(), s.firstOn(), today, terms()).orElse(null);
        jdbc.sql("UPDATE check_schedules SET next_on = CAST(? AS date), status = ? WHERE id = ?")
                .params(next, s.repeat() == Repeat.ONCE ? "DONE" : "ACTIVE", s.id()).update();
    }

    /** The day before the run opens, once; how many students. Silent when the run will be skipped. */
    private int remind(Row s) {
        if (!s.status().equals("ACTIVE") || !today().plusDays(1).equals(s.nextOn()) || s.nextOn().equals(s.notifiedOn())
                || hasOpenRun(s.id())) {
            return 0;
        }
        jdbc.sql("UPDATE check_schedules SET notified_on = next_on WHERE id = ?").param(s.id()).update();
        return tell(rooms(s), s.nextOn(), s.nextOn().plusDays(s.days() - 1));
    }

    // ---------------------------------------------------------------- shared with the follow-up run

    long insertRun(long scheduleId, LocalDate startsOn, LocalDate dueOn, Long followUpOf, List<Long> roomIds) {
        long run = jdbc.sql("""
                        INSERT INTO check_runs (schedule_id, starts_on, due_on, follow_up_of, created_at)
                        VALUES (?, ?, ?, ?, ?) RETURNING id""")
                .params(scheduleId, startsOn, dueOn, followUpOf, now()).query(Long.class).single();
        jdbc.sql("INSERT INTO check_run_rooms (run_id, room_id) SELECT ?, unnest(CAST(? AS bigint[]))")
                .params(run, roomIds.toArray(Long[]::new)).update();
        return run;
    }

    /** Everyone living in these rooms now. */
    int tell(Collection<Long> roomIds, LocalDate from, LocalDate to) {
        record Living(long studentId, String room) {}
        List<Living> living = jdbc.sql("""
                        SELECT DISTINCT ON (k.student_id) k.student_id, bu.code || '-' || r.room_number AS room
                        FROM bookings k JOIN bed_spaces b ON b.id = k.bed_space_id JOIN rooms r ON r.id = b.room_id
                        JOIN buildings bu ON bu.id = r.building_id
                        WHERE r.id = ANY (?) AND k.status IN ('CHECKED_IN', 'OVERSTAY') ORDER BY k.student_id""")
                .param(roomIds.toArray(Long[]::new)).query(Living.class).list();
        living.forEach(l -> notifications.inApp(l.studentId(), "Phòng bạn có lịch kiểm tra",
                "Cán bộ ký túc xá kiểm tra đồ đạc phòng " + l.room() + " từ ngày " + DAY.format(from) + " đến ngày " + DAY.format(to) + "."));
        return living.size();
    }

    LocalDate today() {
        return LocalDate.now(clock);
    }

    // ---------------------------------------------------------------- helpers

    private List<Long> rooms(Row s) {
        String who = switch (CheckViews.Scope.valueOf(s.scope())) {
            case ALL -> "";
            case OCCUPIED -> " AND " + LIVING;
            case EMPTY -> " AND NOT " + LIVING;
        };
        return jdbc.sql("SELECT r.id FROM rooms r WHERE r.building_id = ? AND r.status = 'ACTIVE'" + who + " ORDER BY r.id")
                .param(s.buildingId()).query(Long.class).list();
    }

    private boolean hasOpenRun(long scheduleId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM check_runs WHERE schedule_id = ? AND status = 'OPEN' AND follow_up_of IS NULL)")
                .param(scheduleId).query(Boolean.class).single();
    }

    private List<TermDates> terms() {
        return jdbc.sql("SELECT start_date AS start, end_date AS end FROM academic_terms ORDER BY start_date").query(TermDates.class).list();
    }

    private void requireStart(LocalDate startOn, Repeat repeat) {
        if (!startOn.isAfter(today())) {
            throw invalid("Ngày bắt đầu sớm nhất là ngày mai, để kịp báo trước cho sinh viên");
        }
        if (repeat == Repeat.TERMLY && terms().stream().noneMatch(t -> t.contains(startOn))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "DATE_NOT_IN_TERM",
                    "Lịch lặp mỗi kỳ phải bắt đầu vào một ngày trong kỳ học");
        }
    }

    private static String name(ScheduleRequest r) {
        String s = r.name().strip();
        if (s.length() < 3 || s.length() > 100) {
            throw invalid("Tên lịch phải dài 3–100 ký tự");
        }
        return s;
    }

    private Row lock(long id) {
        return jdbc.sql("SELECT * FROM check_schedules WHERE id = ? FOR UPDATE").param(id).query(Row.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    private static Map<String, Object> values(Row r) {
        return Map.of("name", r.name(), "scope", r.scope(), "repeat", r.repeat().name(), "firstOn", r.firstOn().toString(),
                "nextOn", Objects.toString(r.nextOn(), "Chờ kỳ sau"), "days", r.days(), "status", r.status());
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    static BusinessException invalidState() {
        return new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Trạng thái vừa thay đổi, hãy tải lại");
    }
}
