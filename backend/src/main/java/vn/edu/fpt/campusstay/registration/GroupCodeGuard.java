package vn.edu.fpt.campusstay.registration;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Stops code guessing, the way OTP requests are limited: count recent rows per user in real time (not the business
 * Clock, so demo time travel cannot reset it).
 */
@Component
class GroupCodeGuard {

    static final int MAX_FAILURES_PER_HOUR = 10;

    private final JdbcClient jdbc;
    private Clock clock = Clock.systemUTC();

    GroupCodeGuard(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void checkLimit(long studentId) {
        int failures = jdbc.sql("SELECT count(*) FROM group_code_failures WHERE student_id = ? AND created_at > ?")
                .params(studentId, Timestamp.from(clock.instant().minus(Duration.ofHours(1))))
                .query(Integer.class).single();
        if (failures >= MAX_FAILURES_PER_HOUR) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Bạn đã nhập sai mã nhóm quá nhiều lần. Hãy thử lại sau một giờ.");
        }
    }

    /** Its own transaction: the request that found the wrong code rolls back, the failure must stay. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(long studentId) {
        Instant now = clock.instant();
        jdbc.sql("INSERT INTO group_code_failures (student_id, created_at) VALUES (?, ?)")
                .params(studentId, Timestamp.from(now)).update();
    }
}
