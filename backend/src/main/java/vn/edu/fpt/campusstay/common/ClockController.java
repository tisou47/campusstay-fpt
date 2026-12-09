package vn.edu.fpt.campusstay.common;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Business time for every signed-in user (spec slice 5 §6.1); {@code demo} says whether time travel is on. */
@RestController
class ClockController {

    record ClockView(Instant now, String zone, boolean demo, long offsetSeconds) {}

    private final BusinessClock clock;
    private final boolean demo;

    ClockController(BusinessClock clock, Environment env) {
        this.clock = clock;
        this.demo = env.matchesProfiles("demo");
    }

    @GetMapping("/api/v1/clock")
    ClockView get() {
        return new ClockView(clock.instant(), ClockConfig.ZONE.getId(), demo, clock.offset().toSeconds());
    }
}
