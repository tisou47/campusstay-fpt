package vn.edu.fpt.campusstay.jobs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Runs the jobs (spec slice 5 §4). One tick at a time across the app: a session-level pg advisory lock held on a
 * connection of its own while the jobs run their own transactions. Daily jobs catch up day by day from the day after
 * {@code job_runs.last_run_date} to business today; a job with no row starts today (no backfill).
 */
@Component
public class JobRunner {

    private static final Logger log = LoggerFactory.getLogger(JobRunner.class);
    static final long JOB_LOCK_KEY = 5_000_001L;

    private final DataSource dataSource;
    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final JsonMapper json;
    private final List<InstantJob> instantJobs;
    private final List<DailyJob> dailyJobs;

    public JobRunner(DataSource dataSource, JdbcClient jdbc, TransactionTemplate tx, Clock clock, JsonMapper json,
                     List<InstantJob> instantJobs, List<DailyJob> dailyJobs) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.tx = tx;
        this.clock = clock;
        this.json = json;
        this.instantJobs = instantJobs;
        this.dailyJobs = dailyJobs;
    }

    /** {@code wait}: block until the running tick ends (demo advance); otherwise skip when one is running. */
    public JobReport tick(Instant from, boolean wait) {
        try (Connection lock = dataSource.getConnection()) {
            if (!acquire(lock, wait)) {
                log.info("Job tick skipped: another tick is running");
                return new JobReport(from, clock.instant(), true, List.of());
            }
            try {
                JobReport report = run(from);
                if (!report.items().isEmpty()) {
                    log.info("Job tick {} → {}: {}", report.from(), report.to(), report.items());
                }
                return report;
            } finally {
                try (PreparedStatement ps = lock.prepareStatement("SELECT pg_advisory_unlock(?)")) {
                    ps.setLong(1, JOB_LOCK_KEY);
                    ps.execute();
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Không lấy được khóa chạy tác vụ", e);
        }
    }

    private static boolean acquire(Connection c, boolean wait) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(wait ? "SELECT pg_advisory_lock(?)" : "SELECT pg_try_advisory_lock(?)")) {
            ps.setLong(1, JOB_LOCK_KEY);
            try (ResultSet rs = ps.executeQuery()) {
                return wait || rs.next() && rs.getBoolean(1);
            }
        }
    }

    private JobReport run(Instant from) {
        Instant now = clock.instant();
        List<JobReport.Item> items = new ArrayList<>();
        for (InstantJob job : instantJobs) {
            try {
                Optional<String> summary = job.run(now);
                summary.ifPresent(s -> items.add(new JobReport.Item(job.name(), null, s)));
                record(job.name(), null, now, summary.map(List::of).orElse(List.of()));
            } catch (RuntimeException e) {
                log.error("Job {} failed", job.name(), e);
                items.add(new JobReport.Item(job.name(), null, "Lỗi: " + e.getMessage()));
            }
        }
        LocalDate today = LocalDate.ofInstant(now, clock.getZone());
        for (DailyJob job : dailyJobs) {
            LocalDate last = jdbc.sql("SELECT last_run_date FROM job_runs WHERE job_name = ?").param(job.name())
                    .query(LocalDate.class).optional().orElse(null);
            for (LocalDate day = last == null ? today : last.plusDays(1); !day.isAfter(today); day = day.plusDays(1)) {
                LocalDate d = day;
                try {
                    List<String> lines = tx.execute(s -> {
                        List<String> out = job.run(d);
                        record(job.name(), d, now, out);
                        return out;
                    });
                    lines.forEach(line -> items.add(new JobReport.Item(job.name(), d, line)));
                } catch (RuntimeException e) {
                    // The day rolled back with its progress row: the next tick runs it again in full.
                    log.error("Job {} failed on {}", job.name(), d, e);
                    items.add(new JobReport.Item(job.name(), d, "Lỗi, sẽ chạy lại ở lượt sau: " + e.getMessage()));
                    break;
                }
            }
        }
        return new JobReport(from, now, false, items);
    }

    private void record(String name, LocalDate day, Instant now, List<String> result) {
        jdbc.sql("""
                        INSERT INTO job_runs (job_name, last_run_date, last_run_at, last_result) VALUES (?, ?, ?, CAST(? AS jsonb))
                        ON CONFLICT (job_name) DO UPDATE SET last_run_date = EXCLUDED.last_run_date,
                            last_run_at = EXCLUDED.last_run_at, last_result = EXCLUDED.last_result""")
                .params(name, day, Timestamp.from(now), json.writeValueAsString(result)).update();
    }
}
