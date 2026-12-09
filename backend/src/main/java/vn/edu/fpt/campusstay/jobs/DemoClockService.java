package vn.edu.fpt.campusstay.jobs;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessClock;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.time.Duration;
import java.time.Instant;

/**
 * Demo time travel (spec slice 5 §3, §6.1): forward only, at most 400 days a step. The offset lives in demo_clock so a
 * restart keeps it; the jobs then run at once and their report goes back to the caller.
 */
@Service
@Profile("demo")
public class DemoClockService {

    static final Duration MAX_STEP = Duration.ofDays(400);

    private final JdbcClient jdbc;
    private final BusinessClock clock;
    private final JobRunner runner;

    public DemoClockService(JdbcClient jdbc, BusinessClock clock, JobRunner runner) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.runner = runner;
    }

    @PostConstruct
    void init() {
        load(clock);
    }

    /** Sets {@code target}'s offset from the stored one, as at startup. */
    public void load(BusinessClock target) {
        long seconds = jdbc.sql("SELECT offset_seconds FROM demo_clock WHERE id = 1").query(Long.class).single();
        target.setOffset(Duration.ofSeconds(seconds));
    }

    /** One advance at a time, so the stored and in-memory offsets never cross. */
    public synchronized JobReport advance(Integer hours, Integer days) {
        long h = hours == null ? 0 : hours;
        long d = days == null ? 0 : days;
        if (h < 0 || d < 0 || h + d == 0) {
            throw invalid("Số giờ và số ngày phải từ 0 trở lên, và phải tua ít nhất 1 giờ");
        }
        Duration by = Duration.ofHours(h).plusDays(d);
        if (by.compareTo(MAX_STEP) > 0) {
            throw invalid("Mỗi lần chỉ tua tối đa 400 ngày");
        }
        Instant from = clock.instant();
        long total = jdbc.sql("""
                        UPDATE demo_clock SET offset_seconds = offset_seconds + ?, updated_at = now(), updated_by = ?
                        WHERE id = 1 RETURNING offset_seconds""")
                .params(by.toSeconds(), CurrentUser.id()).query(Long.class).single();
        clock.setOffset(Duration.ofSeconds(total));
        return runner.tick(from, true);
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_ADVANCE", message);
    }
}
