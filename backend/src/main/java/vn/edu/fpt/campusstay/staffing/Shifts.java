package vn.edu.fpt.campusstay.staffing;

import org.springframework.http.HttpStatus;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shift rules on plain values (spec nhan-vien-theo-khu 5.2): a shift is a weekday (1 = Monday … 7 = Sunday) and two
 * "HH:mm" times, Vietnam time; an end before the start runs past midnight. Minutes are counted from the week's Monday
 * 00:00, so a shift is the half-open span [start, end): on duty from the start minute, off at the end minute.
 */
public final class Shifts {

    public record Shift(int weekday, String startsAt, String endsAt) {}

    static final int MAX = 21;
    private static final int DAY = 24 * 60;
    private static final int WEEK = 7 * DAY;
    private static final Pattern HH_MM = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");

    private Shifts() {}

    /** 422 SHIFT_INVALID for a weekday outside 1–7, a time not "HH:mm" or a start equal to its end; TOO_MANY_SHIFTS over 21. */
    public static void validate(List<Shift> shifts) {
        if (shifts.size() > MAX) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TOO_MANY_SHIFTS", "Tối đa " + MAX + " ca một tuần");
        }
        for (Shift s : shifts) {
            if (s == null || s.weekday() < 1 || s.weekday() > 7 || !time(s.startsAt()) || !time(s.endsAt())
                    || s.startsAt().equals(s.endsAt())) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SHIFT_INVALID",
                        "Ca trực cần thứ từ Thứ Hai đến Chủ nhật, giờ dạng 08:00, giờ bắt đầu khác giờ kết thúc");
            }
        }
    }

    /**
     * 422 SHIFTS_OVERLAP when two shifts of {@code week} share a minute, or one meets a shift of the week before or after.
     * {@code cyclic}: a template, whose Sunday night runs into its own Monday.
     */
    public static void requireNoOverlap(List<Shift> week, List<Shift> before, List<Shift> after, boolean cyclic) {
        List<long[]> others = new ArrayList<>();
        before.forEach(s -> others.add(span(s, -WEEK)));
        after.forEach(s -> others.add(span(s, WEEK)));
        for (int i = 0; i < week.size(); i++) {
            long[] a = span(week.get(i), 0);
            for (int j = i + 1; j < week.size(); j++) {
                long[] b = span(week.get(j), 0);
                if (overlap(a, b) || cyclic && (overlap(a, shift(b, WEEK)) || overlap(a, shift(b, -WEEK)))) {
                    throw overlapping();
                }
            }
            for (long[] o : others) {
                if (overlap(a, o)) {
                    throw overlapping();
                }
            }
        }
    }

    /** On duty at {@code now} (Vietnam time) in the week starting {@code monday}, counting last week's shifts running into it. */
    public static boolean onDuty(List<Shift> thisWeek, List<Shift> lastWeek, LocalDate monday, LocalDateTime now) {
        long t = Duration.between(monday.atStartOfDay(), now).toMinutes();
        return thisWeek.stream().anyMatch(s -> contains(span(s, 0), t)) || lastWeek.stream().anyMatch(s -> contains(span(s, -WEEK), t));
    }

    private static boolean time(String s) {
        return s != null && HH_MM.matcher(s).matches();
    }

    private static long[] span(Shift s, long offset) {
        int from = LocalTime.parse(s.startsAt()).toSecondOfDay() / 60;
        int to = LocalTime.parse(s.endsAt()).toSecondOfDay() / 60;
        long start = (s.weekday() - 1L) * DAY + from + offset;
        return new long[]{start, start + Math.floorMod(to - from, DAY)};
    }

    private static long[] shift(long[] span, long by) {
        return new long[]{span[0] + by, span[1] + by};
    }

    private static boolean overlap(long[] a, long[] b) {
        return a[0] < b[1] && b[0] < a[1];
    }

    private static boolean contains(long[] span, long t) {
        return span[0] <= t && t < span[1];
    }

    private static BusinessException overlapping() {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SHIFTS_OVERLAP", "Các ca trực bị chồng giờ nhau");
    }
}
