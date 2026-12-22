package vn.edu.fpt.campusstay.staffing;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.maintenance.TicketQueue;
import vn.edu.fpt.campusstay.staffing.Shifts.Shift;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Who looks after which building, and their weekly shifts (spec nhan-vien-theo-khu 5.1, 5.2, 5.5.1; plan decisions 1–3, 6).
 * Being on duty is worked out when read, never stored. Buildings are never a permission: they only filter and assign.
 */
@Service
public class StaffingService {

    public record BuildingRef(long id, String code) {}

    public record Person(long id, String fullName, String email, boolean onDuty, long heldTickets, List<BuildingRef> buildings,
                         boolean custom, List<Shift> shifts, List<Shift> template) {}

    public record Gap(long buildingId, String buildingCode, String kind) {}

    public record Board(LocalDate week, boolean editable, List<Person> people, List<Gap> gaps) {}

    public record Mine(List<BuildingRef> buildings) {}

    private record Account(long id, String fullName, String email) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final StaffRoster roster;
    private final TicketQueue queue;

    public StaffingService(JdbcClient jdbc, Clock clock, AuditService audit, StaffRoster roster, TicketQueue queue) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.roster = roster;
        this.queue = queue;
    }

    // ---- reading ----

    /** The week holding {@code day} (this week when null); locked accounts are not on it. */
    @Transactional(readOnly = true)
    public Board board(LocalDate day) {
        requireStaff();
        LocalDate week = StaffRoster.monday(day == null ? today() : day);
        Instant now = clock.instant();
        List<Person> people = jdbc.sql("""
                        SELECT id, full_name, email FROM users
                        WHERE enabled AND student_id IS NULL AND roles && ARRAY['DORM_STAFF', 'DORM_MANAGER']::text[]
                        ORDER BY full_name, email""")
                .query(Account.class).list().stream().map(a -> {
                    Optional<Long> custom = roster.custom(a.id(), week);
                    return new Person(a.id(), a.fullName(), a.email(), roster.onDuty(a.id(), now), heldTickets(a.id()), buildingsOf(a.id()),
                            custom.isPresent(), roster.shifts(custom.or(() -> roster.template(a.id(), week))),
                            roster.shifts(roster.template(a.id(), week)));
                }).toList();
        List<Gap> gaps = new ArrayList<>();
        for (BuildingRef b : jdbc.sql("SELECT id, code FROM buildings WHERE active ORDER BY code").query(BuildingRef.class).list()) {
            List<Person> here = people.stream().filter(p -> p.buildings().contains(b)).toList();
            if (here.isEmpty()) {
                gaps.add(new Gap(b.id(), b.code(), "NO_STAFF"));
            } else if (here.stream().allMatch(p -> p.shifts().isEmpty())) {
                gaps.add(new Gap(b.id(), b.code(), "NO_SHIFT"));
            }
        }
        return new Board(week, manager() && !passed(week), people, gaps);
    }

    @Transactional(readOnly = true)
    public Mine mine() {
        requireStaff();
        return new Mine(buildingsOf(CurrentUser.id()));
    }

    // ---- changing ----

    @Transactional
    public void setBuildings(long userId, List<Long> buildingIds) {
        requireManager();
        Set<Long> wanted = new HashSet<>(buildingIds);
        if (wanted.contains(null)) {
            throw buildingInvalid();
        }
        lockTarget(userId);
        List<Long> before = jdbc.sql("SELECT building_id FROM staff_buildings WHERE user_id = ? ORDER BY building_id")
                .param(userId).query(Long.class).list();
        // A building closed after they got it may stay; only one added now must be in use.
        if (jdbc.sql("SELECT count(*) FROM buildings WHERE id = ANY (?) AND (active OR id = ANY (?))")
                .params(wanted.toArray(Long[]::new), before.toArray(Long[]::new)).query(Long.class).single() != wanted.size()) {
            throw buildingInvalid();
        }
        jdbc.sql("DELETE FROM staff_buildings WHERE user_id = ? AND NOT building_id = ANY (?)")
                .params(userId, wanted.toArray(Long[]::new)).update();
        // Their unfinished tickets of a building they leave go back to the queue (5.1.2).
        for (long gone : before) {
            if (!wanted.contains(gone)) {
                queue.release(userId, gone);
            }
        }
        for (long id : wanted) {
            jdbc.sql("INSERT INTO staff_buildings (user_id, building_id) VALUES (?, ?) ON CONFLICT DO NOTHING").params(userId, id).update();
        }
        audit.record("STAFF_BUILDINGS_SET", AuditTarget.account(userId), Map.of("buildingIds", before),
                Map.of("buildingIds", wanted.stream().sorted().toList()), null);
    }

    /** The template from this Monday on: weeks already passed keep the template they had (decision 1). */
    @Transactional
    public void setTemplate(long userId, List<Shift> shifts) {
        requireManager();
        Shifts.validate(shifts);
        lockTarget(userId);
        Shifts.requireNoOverlap(shifts, List.of(), List.of(), true);
        LocalDate week = StaffRoster.monday(today());
        save(userId, week, true, shifts);
        audit.record("STAFF_SHIFTS_SET", AuditTarget.account(userId), null, Map.of("template", true, "from", week.toString(), "shifts", shifts), null);
    }

    /** A week of its own; an empty list is a week off. */
    @Transactional
    public void setWeek(long userId, LocalDate week, List<Shift> shifts) {
        requireManager();
        requireOpenWeek(week);
        Shifts.validate(shifts);
        lockTarget(userId);
        Shifts.requireNoOverlap(shifts, roster.effective(userId, week.minusWeeks(1)), roster.effective(userId, week.plusWeeks(1)), false);
        save(userId, week, false, shifts);
        audit.record("STAFF_SHIFTS_SET", AuditTarget.account(userId), null, Map.of("week", week.toString(), "shifts", shifts), null);
    }

    /** Back to the template. */
    @Transactional
    public void resetWeek(long userId, LocalDate week) {
        requireManager();
        requireOpenWeek(week);
        lockTarget(userId);
        jdbc.sql("DELETE FROM staff_schedules WHERE user_id = ? AND week_start = ? AND NOT is_template").params(userId, week).update();
        audit.record("STAFF_WEEK_RESET", AuditTarget.account(userId), null, Map.of("week", week.toString()), null);
    }

    // ---- shared ----

    /** A staff or dorm manager account, row-locked so building and shift changes queue up; 404 for anyone else. */
    void lockTarget(long userId) {
        jdbc.sql("""
                        SELECT id FROM users WHERE id = ? AND student_id IS NULL AND roles && ARRAY['DORM_STAFF', 'DORM_MANAGER']::text[]
                        FOR UPDATE""")
                .param(userId).query(Long.class).optional()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy cán bộ hoặc quản lý KTX này"));
    }

    private void save(long userId, LocalDate week, boolean template, List<Shift> shifts) {
        long id = jdbc.sql("""
                        INSERT INTO staff_schedules (user_id, week_start, is_template) VALUES (?, ?, ?)
                        ON CONFLICT (user_id, week_start, is_template) DO UPDATE SET week_start = EXCLUDED.week_start RETURNING id""")
                .params(userId, week, template).query(Long.class).single();
        jdbc.sql("DELETE FROM staff_shifts WHERE schedule_id = ?").param(id).update();
        for (Shift s : shifts) {
            jdbc.sql("INSERT INTO staff_shifts (schedule_id, weekday, starts_at, ends_at) VALUES (?, ?, CAST(? AS time), CAST(? AS time))")
                    .params(id, s.weekday(), s.startsAt(), s.endsAt()).update();
        }
    }

    private List<BuildingRef> buildingsOf(long userId) {
        return jdbc.sql("""
                        SELECT b.id, b.code FROM staff_buildings sb JOIN buildings b ON b.id = sb.building_id
                        WHERE sb.user_id = ? ORDER BY b.code""")
                .param(userId).query(BuildingRef.class).list();
    }

    private long heldTickets(long userId) {
        return jdbc.sql("SELECT count(*) FROM maintenance_requests WHERE assignee_id = ? AND status IN ('OPEN', 'IN_PROGRESS')")
                .param(userId).query(Long.class).single();
    }

    private void requireOpenWeek(LocalDate week) {
        if (week.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "WEEK_NOT_MONDAY", "Tuần phải bắt đầu từ thứ Hai");
        }
        if (passed(week)) {
            throw new BusinessException(HttpStatus.CONFLICT, "WEEK_PASSED", "Tuần này đã qua, không sửa được lịch");
        }
    }

    private boolean passed(LocalDate week) {
        return !week.plusWeeks(1).isAfter(today());
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
    }

    private static BusinessException buildingInvalid() {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "BUILDING_INVALID", "Có tòa không tồn tại hoặc đã ngừng dùng");
    }

    static boolean manager() {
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
}
