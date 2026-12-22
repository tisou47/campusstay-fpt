package vn.edu.fpt.campusstay.staffing;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.staffing.Shifts.Shift;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

/** Reads who works where and when; shared by the staffing pages and the ticket queue. Never locks, never writes. */
@Component
public class StaffRoster {

    private final JdbcClient jdbc;

    public StaffRoster(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Within one of {@code userId}'s shifts at {@code now}, counting last week's shifts running into this one (5.2.6). */
    public boolean onDuty(long userId, Instant now) {
        LocalDateTime local = LocalDateTime.ofInstant(now, ClockConfig.ZONE);
        LocalDate week = monday(local.toLocalDate());
        return Shifts.onDuty(effective(userId, week), effective(userId, week.minusWeeks(1)), week, local);
    }

    /** The shifts in force in {@code week}: its own, else the newest template started by then. */
    public List<Shift> effective(long userId, LocalDate week) {
        return shifts(custom(userId, week).or(() -> template(userId, week)));
    }

    /** The buildings {@code userId} looks after; empty when none. */
    public List<Long> buildingIds(long userId) {
        return jdbc.sql("SELECT building_id FROM staff_buildings WHERE user_id = ? ORDER BY building_id").param(userId).query(Long.class).list();
    }

    Optional<Long> custom(long userId, LocalDate week) {
        return jdbc.sql("SELECT id FROM staff_schedules WHERE user_id = ? AND week_start = ? AND NOT is_template")
                .params(userId, week).query(Long.class).optional();
    }

    Optional<Long> template(long userId, LocalDate week) {
        return jdbc.sql("""
                        SELECT id FROM staff_schedules WHERE user_id = ? AND is_template AND week_start <= ?
                        ORDER BY week_start DESC LIMIT 1""")
                .params(userId, week).query(Long.class).optional();
    }

    List<Shift> shifts(Optional<Long> scheduleId) {
        return scheduleId.map(id -> jdbc.sql("""
                        SELECT weekday, to_char(starts_at, 'HH24:MI') AS starts_at, to_char(ends_at, 'HH24:MI') AS ends_at
                        FROM staff_shifts WHERE schedule_id = ? ORDER BY weekday, starts_at""")
                .param(id).query(Shift.class).list()).orElse(List.of());
    }

    static LocalDate monday(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
