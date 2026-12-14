package vn.edu.fpt.campusstay.jobs;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.time.Clock;

/** Demo toolbar (spec slice 5 §6.1). The bean does not exist outside the demo profile, so the paths answer 404. */
@Profile("demo")
@RestController
@RequestMapping("/api/v1/demo")
@PreAuthorize("hasAnyRole('DORM_MANAGER', 'SUPER_ADMIN')")
class DemoController {

    record AdvanceRequest(Integer hours, Integer days) {}

    private final DemoClockService demoClock;
    private final JobRunner runner;
    private final Clock clock;

    DemoController(DemoClockService demoClock, JobRunner runner, Clock clock) {
        this.demoClock = demoClock;
        this.runner = runner;
        this.clock = clock;
    }

    @PostMapping("/clock/advance")
    JobReport advance(@RequestBody AdvanceRequest r) {
        return demoClock.advance(r.hours(), r.days());
    }

    /** Runs the jobs now without moving time, so the demo need not wait for the next minute. Never waits (lát 26 dòng 28). */
    @PostMapping("/jobs/run")
    JobReport run() {
        JobReport r = runner.tick(clock.instant(), false);
        if (r.skipped()) {
            throw new BusinessException(HttpStatus.CONFLICT, "JOB_RUNNING", "Tác vụ đang chạy, thử lại sau ít phút");
        }
        return r;
    }
}
