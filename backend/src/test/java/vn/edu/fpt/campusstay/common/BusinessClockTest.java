package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessClockTest {

    @Test
    void offsetAddsToBase() {
        Instant base = Instant.parse("2026-12-09T20:00:00Z"); // 03:00 on 10/12 in Vietnam
        BusinessClock clock = new BusinessClock(Clock.fixed(base, ZoneOffset.UTC));
        assertThat(clock.instant()).isEqualTo(base);
        assertThat(clock.getZone()).isEqualTo(ClockConfig.ZONE);
        assertThat(LocalDate.now(clock)).isEqualTo(LocalDate.parse("2026-12-10"));

        clock.setOffset(Duration.ofDays(5));
        assertThat(clock.offset()).isEqualTo(Duration.ofDays(5));
        assertThat(clock.instant()).isEqualTo(base.plus(Duration.ofDays(5)));
        assertThat(LocalDate.now(clock)).isEqualTo(LocalDate.parse("2026-12-15"));
    }
}
