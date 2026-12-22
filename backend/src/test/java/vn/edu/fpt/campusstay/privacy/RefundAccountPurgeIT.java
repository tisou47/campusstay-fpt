package vn.edu.fpt.campusstay.privacy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec 2026-12-23 quyen-rieng-tu 5.4: the refund account goes REFUND_ACCOUNT_KEEP_DAYS (90) after its last use. */
class RefundAccountPurgeIT extends OperationsTestBase {

    @Autowired JobRunner runner;

    long a;
    long left;

    @BeforeEach
    void account() {
        a = student("SE170001", Gender.MALE);
        left = booking(a, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_OUT");
        jdbc.sql("INSERT INTO refund_accounts VALUES (?, '970436', '0123456789', 'CHU TK', ?)").params(a, ts(NOW.minus(Duration.ofDays(30)))).update();
    }

    void refund(String refundedAt, String exportedAt) {
        jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at, refunded_at, exported_at)
                        VALUES (?, ?, 'ROOM_FEE', 1000, 'x', now(), CAST(? AS timestamptz), CAST(? AS timestamptz))""")
                .params(a, left, refundedAt, exportedAt).update();
    }

    /** Runs the jobs {@code days} business days after NOW (2026-12-09). */
    boolean keptAfter(int days) {
        clock.set(NOW.plus(Duration.ofDays(days)));
        runner.tick(clock.instant(), true);
        return count("SELECT count(*) FROM refund_accounts WHERE student_id = ?", a) == 1;
    }

    @Test
    void goesTheDayAfterTheLastDay_countedFromTheLastRefund() {
        refund("2026-12-09T03:00:00Z", null);
        assertThat(keptAfter(90)).isTrue();
        assertThat(keptAfter(91)).isFalse();
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'REFUND_ACCOUNT_PURGE' AND target_id = ?", String.valueOf(a))).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE coalesce(before_state::text, '') || coalesce(after_state::text, '') LIKE '%6789%'")).isZero();
    }

    @Test
    void neverRefunded_countsFromTheLastEdit() {
        assertThat(keptAfter(60)).isTrue();
        assertThat(keptAfter(61)).isFalse();
    }

    @Test
    void staysWhileMoneyIsOwed_orTheStudentLivesHere() {
        refund("2026-09-01T03:00:00Z", null);
        refund(null, "2026-12-09T03:00:00Z"); // in the bank file, not marked sent
        assertThat(keptAfter(200)).isTrue();
        jdbc.sql("UPDATE refunds SET refunded_at = '2026-12-09T03:00:00Z'").update();
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN', term_id = ? WHERE id = ?").params(spring, left).update();
        jdbc.sql("UPDATE academic_terms SET end_date = '2028-01-01' WHERE id = ?").param(spring).update();
        assertThat(keptAfter(201)).isTrue();
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(left).update();
        assertThat(keptAfter(202)).isFalse();
    }
}
