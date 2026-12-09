package vn.edu.fpt.campusstay.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Business time source (real time + demo offset). Business code must inject this Clock instead of calling now(). */
@Configuration
public class ClockConfig {

    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Bean
    BusinessClock clock() {
        return new BusinessClock(Clock.system(ZONE));
    }
}
