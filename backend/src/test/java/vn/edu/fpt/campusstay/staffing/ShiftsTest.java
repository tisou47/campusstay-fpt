package vn.edu.fpt.campusstay.staffing;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.staffing.Shifts.Shift;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec nhan-vien-theo-khu 5.2.3, 5.2.6 and plan decisions 2, 3: pure rules, no database. */
class ShiftsTest {

    private static final LocalDate MONDAY = LocalDate.parse("2026-12-07");

    private static Shift s(int weekday, String from, String to) {
        return new Shift(weekday, from, to);
    }

    private static String code(Runnable r) {
        try {
            r.run();
            return null;
        } catch (BusinessException e) {
            return e.code();
        }
    }

    @Test
    void badShifts_areRefusedWithTheirCode() {
        assertThat(code(() -> Shifts.validate(List.of(s(0, "08:00", "16:00"))))).isEqualTo("SHIFT_INVALID");
        assertThat(code(() -> Shifts.validate(List.of(s(8, "08:00", "16:00"))))).isEqualTo("SHIFT_INVALID");
        assertThat(code(() -> Shifts.validate(List.of(s(1, "08:00", "08:00"))))).isEqualTo("SHIFT_INVALID");
        assertThat(code(() -> Shifts.validate(List.of(s(1, "8h", "16:00"))))).isEqualTo("SHIFT_INVALID");
        assertThat(code(() -> Shifts.validate(List.of(s(1, "24:00", "16:00"))))).isEqualTo("SHIFT_INVALID");
        assertThat(code(() -> Shifts.validate(List.of(s(1, null, "16:00"))))).isEqualTo("SHIFT_INVALID");
        assertThat(code(() -> Shifts.validate(Collections.nCopies(22, s(1, "08:00", "09:00"))))).isEqualTo("TOO_MANY_SHIFTS");
        assertThat(code(() -> Shifts.validate(List.of(s(1, "08:00", "16:00"), s(1, "22:00", "06:00"))))).isNull();
    }

    @Test
    void overlapInsideAWeek_isRefused_touchingShiftsAreFine() {
        assertThat(code(() -> Shifts.requireNoOverlap(List.of(s(1, "08:00", "16:00"), s(1, "15:59", "18:00")), List.of(), List.of(), false)))
                .isEqualTo("SHIFTS_OVERLAP");
        // A night shift runs into the next morning.
        assertThat(code(() -> Shifts.requireNoOverlap(List.of(s(1, "22:00", "06:00"), s(2, "05:00", "08:00")), List.of(), List.of(), false)))
                .isEqualTo("SHIFTS_OVERLAP");
        assertThat(code(() -> Shifts.requireNoOverlap(List.of(s(1, "08:00", "16:00"), s(1, "16:00", "22:00"), s(1, "22:00", "08:00")),
                List.of(), List.of(), false))).isNull();
    }

    @Test
    void aTemplateWrapsAround_sundayNightMeetsMondayMorning() {
        List<Shift> week = List.of(s(7, "22:00", "06:00"), s(1, "05:00", "08:00"));
        assertThat(code(() -> Shifts.requireNoOverlap(week, List.of(), List.of(), true))).isEqualTo("SHIFTS_OVERLAP");
        // Not cyclic: one week alone has no next Monday.
        assertThat(code(() -> Shifts.requireNoOverlap(week, List.of(), List.of(), false))).isNull();
    }

    @Test
    void aCustomWeek_isCheckedAgainstTheWeeksAroundIt() {
        assertThat(code(() -> Shifts.requireNoOverlap(List.of(s(1, "05:00", "08:00")), List.of(s(7, "22:00", "06:00")), List.of(), false)))
                .isEqualTo("SHIFTS_OVERLAP");
        assertThat(code(() -> Shifts.requireNoOverlap(List.of(s(7, "22:00", "06:00")), List.of(), List.of(s(1, "05:00", "08:00")), false)))
                .isEqualTo("SHIFTS_OVERLAP");
        assertThat(code(() -> Shifts.requireNoOverlap(List.of(s(1, "06:00", "08:00")), List.of(s(7, "22:00", "06:00")),
                List.of(s(1, "05:00", "08:00")), false))).isNull();
    }

    private static boolean on(List<Shift> thisWeek, List<Shift> lastWeek, String at) {
        return Shifts.onDuty(thisWeek, lastWeek, MONDAY, LocalDateTime.parse(at));
    }

    @Test
    void onDuty_fromTheStartMinute_untilTheEnd() {
        List<Shift> morning = List.of(s(2, "08:00", "16:00"));
        assertThat(on(morning, List.of(), "2026-12-08T07:59")).isFalse();
        assertThat(on(morning, List.of(), "2026-12-08T08:00")).isTrue();
        assertThat(on(morning, List.of(), "2026-12-08T15:59")).isTrue();
        assertThat(on(morning, List.of(), "2026-12-08T16:00")).isFalse();
        assertThat(on(morning, List.of(), "2026-12-09T09:00")).isFalse();
    }

    @Test
    void aNightShift_carriesOverMidnight_andOverTheWeekEnd() {
        List<Shift> night = List.of(s(3, "22:00", "06:00"));
        assertThat(on(night, List.of(), "2026-12-10T05:59")).isTrue();
        assertThat(on(night, List.of(), "2026-12-10T06:00")).isFalse();
        // Last week's Sunday night shift still runs this Monday morning, whatever this week says.
        assertThat(on(List.of(), List.of(s(7, "22:00", "06:00")), "2026-12-07T05:00")).isTrue();
        assertThat(on(List.of(), List.of(s(7, "22:00", "06:00")), "2026-12-07T06:00")).isFalse();
        // This week's Sunday night belongs to this week until next Monday.
        assertThat(on(List.of(s(7, "22:00", "06:00")), List.of(), "2026-12-13T23:00")).isTrue();
    }
}
