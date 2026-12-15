package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Lát 23, lỗi 53: số ngày quá hạn theo ngày lịch Việt Nam, ít nhất 1. */
class OverdueDaysTest {

    static Instant vn(String local) {
        return java.time.LocalDateTime.parse(local).atZone(ClockConfig.ZONE).toInstant();
    }

    @Test
    void sameDay_twoHoursLate_isOne() {
        assertThat(OverdueDays.between(vn("2026-12-01T10:00:00"), vn("2026-12-01T12:00:00"))).isEqualTo(1);
    }

    // R5: TC-136
    @Test
    void crossMidnight_tenMinutesLate_isOne() {
        assertThat(OverdueDays.between(vn("2026-12-01T23:55:00"), vn("2026-12-02T00:05:00"))).isEqualTo(1);
    }

    @Test
    void threeCalendarDays() {
        assertThat(OverdueDays.between(vn("2026-12-01T10:00:00"), vn("2026-12-04T09:00:00"))).isEqualTo(3);
    }

    @Test
    void notYetDue_isZero() {
        assertThat(OverdueDays.between(vn("2026-12-04T10:00:00"), vn("2026-12-01T09:00:00"))).isZero();
    }
}
