package vn.edu.fpt.campusstay.jobs;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.MutableClock;
import vn.edu.fpt.campusstay.auth.Role;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lát 31 (T2, 32): the two SQL files behind deploy/demo-mark.sh and deploy/restore.sh, run here as they are fed to
 * psql, on a fresh demo seed. load() stands for the backend restart the scripts do. Ordered: the first test needs the
 * seed untouched, the last one advances the clock for good.
 */
@ActiveProfiles("demo")
@TestPropertySource(properties = "app.test.context=demo-mark")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DemoMarkSqlIT extends IntegrationTest {

    static final Instant MARK = OffsetDateTime.parse("2026-11-03T08:00+07:00").toInstant();

    @Autowired JdbcClient jdbc;
    @Autowired DataSource dataSource;
    @Autowired MutableClock clock;
    @Autowired DemoClockService demoClock;
    @Autowired JobRunner runner;

    void runFile(String name, String setting) throws Exception {
        // One session, statement by statement, as psql runs them; pooled connections must not keep an old setting.
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            try {
                if (setting != null) {
                    s.execute(setting);
                }
                s.execute(Files.readString(Path.of("../deploy/" + name)));
            } finally {
                s.execute("RESET ALL");
            }
        }
        demoClock.load(clock);
    }

    void assertNear(Instant expected) {
        assertThat(Duration.between(expected, clock.instant()).abs()).isLessThan(Duration.ofSeconds(60));
    }

    /** What a presenter would see change: rows by status, invoices, how far the daily jobs ran. */
    List<String> snapshot() {
        return jdbc.sql("""
                SELECT 'app ' || status || ' ' || count(*) FROM room_applications GROUP BY status
                UNION ALL SELECT 'booking ' || status || ' ' || count(*) FROM bookings GROUP BY status
                UNION ALL SELECT 'invoice ' || status || ' ' || count(*) FROM invoices GROUP BY status
                UNION ALL SELECT 'term ' || code || ' ' || status FROM academic_terms
                UNION ALL SELECT 'job ' || job_name || ' ' || coalesce(last_run_date::text, '-') FROM job_runs
                ORDER BY 1""").query(String.class).list();
    }

    @Test
    @Order(1)
    void driftTwoDays_backToMark_sameAsFresh() throws Exception {
        assertNear(MARK);
        runner.tick(clock.instant(), true); // the backend ticks the jobs as soon as it starts
        List<String> fresh = snapshot();

        // Reset two days before the demo: real time carries the demo clock along and the jobs run those days.
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 2 * 86400 WHERE id = 1").update();
        demoClock.load(clock);
        runner.tick(clock.instant(), true);
        assertNear(MARK.plus(Duration.ofDays(2)));

        runFile("dat-moc-gio-demo.sql", null);
        runFile("dat-moc-gio-demo.sql", null); // twice by accident changes nothing more
        runner.tick(clock.instant(), true);
        assertNear(MARK);
        assertThat(snapshot()).isEqualTo(fresh);
    }

    @Test
    @Order(2)
    void customMark() throws Exception {
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 2 * 86400 WHERE id = 1").update();
        demoClock.load(clock);
        runFile("dat-moc-gio-demo.sql", "SET campusstay.moc = '2026-11-04 09:30'");
        assertNear(OffsetDateTime.parse("2026-11-04T09:30+07:00").toInstant());
        runFile("dat-moc-gio-demo.sql", null);
        assertNear(MARK);
    }

    /** restore.sh: the dump was made a day ago; the demo clock must read what it read then, not a day later. */
    @Test
    @Order(3)
    void restore_keepsDemoTime() throws Exception {
        Instant demoAtDump = clock.instant();
        // The line pg_restore -l prints under TZ=UTC, as restore.sh reads it.
        String dumpAt = jdbc.sql("SELECT to_char((now() - interval '1 day') AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS') || ' UTC'").query(String.class).single();
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 86400 WHERE id = 1").update(); // a day passes
        demoClock.load(clock);

        runFile("giu-gio-demo.sql", "SET campusstay.dump_at = '" + dumpAt + "'");
        assertNear(demoAtDump);
        runFile("dat-moc-gio-demo.sql", null);
    }

    /** A real server never had an offset: restoring its backup must not make one. */
    @Test
    @Order(4)
    void restore_realServer_offsetStaysZero() throws Exception {
        jdbc.sql("UPDATE demo_clock SET offset_seconds = 0 WHERE id = 1").update();
        runFile("giu-gio-demo.sql", "SET campusstay.dump_at = '2026-01-01 00:00+00'");
        assertThat(jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single()).isZero();
        // Months past the mark: the mark file refuses that, so put the clock back directly.
        jdbc.sql("UPDATE demo_clock SET offset_seconds = floor(extract(epoch FROM timestamptz '2026-11-03 08:00+07' - now())) WHERE id = 1").update();
        demoClock.load(clock);
    }

    /**
     * More than two days past the mark, the daily jobs may already have changed data (they run every minute on the
     * demo clock, Tua or not): refuse rather than pull the clock back over it.
     */
    @Test
    @Order(5)
    void refusesWhenDriftedMoreThanTwoDays() throws Exception {
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 3 * 86400 WHERE id = 1").update();
        demoClock.load(clock);
        long before = jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single();

        assertThatThrownBy(() -> runFile("dat-moc-gio-demo.sql", null)).hasMessageContaining("demo-reset");
        assertThat(jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single()).isEqualTo(before);

        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds - 3 * 86400 WHERE id = 1").update();
        demoClock.load(clock);
    }

    /** A mark ahead of the demo clock is an advance nobody recorded: a later default mark would pull data back. */
    @Test
    @Order(6)
    void refusesMarkAheadOfDemoClock() throws Exception {
        long before = jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single();
        assertThatThrownBy(() -> runFile("dat-moc-gio-demo.sql", "SET campusstay.moc = '2026-11-20 08:00'"))
                .hasMessageContaining("demo-reset");
        assertThat(jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single()).isEqualTo(before);
    }

    @Test
    @Order(9)
    void refusesAfterAdvance() throws Exception {
        mvc.perform(post("/api/v1/demo/clock/advance").header("Authorization", bearer(Role.DORM_MANAGER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"hours\":1}")).andExpect(status().isOk());
        long before = jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single();

        assertThatThrownBy(() -> runFile("dat-moc-gio-demo.sql", null)).hasMessageContaining("demo-reset");
        assertThat(jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single()).isEqualTo(before);
    }
}
