package vn.edu.fpt.campusstay.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Lát 23, lỗi 53: số ngày quá hạn theo ngày lịch Việt Nam; ít nhất 1 khi đã quá hạn, 0 khi chưa. */
public final class OverdueDays {

    private OverdueDays() {}

    public static int between(Instant dueAt, Instant now) {
        if (!now.isAfter(dueAt)) {
            return 0;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.ofInstant(dueAt, ClockConfig.ZONE), LocalDate.ofInstant(now, ClockConfig.ZONE));
        return (int) Math.max(1, days);
    }
}
