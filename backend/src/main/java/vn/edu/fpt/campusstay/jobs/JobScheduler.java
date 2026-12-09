package vn.edu.fpt.campusstay.jobs;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;

/** Ticks the jobs every minute (spec slice 5 §4). Tests turn it off and call {@link JobRunner#tick} themselves. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.jobs.scheduler-enabled", havingValue = "true", matchIfMissing = true)
class JobScheduler {

    private final JobRunner runner;
    private final Clock clock;

    JobScheduler(JobRunner runner, Clock clock) {
        this.runner = runner;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    void tick() {
        runner.tick(clock.instant(), false);
    }
}
