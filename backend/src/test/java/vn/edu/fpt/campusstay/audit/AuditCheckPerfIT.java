package vn.edu.fpt.campusstay.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Slice 15 spec 7: a chain of 50,000 rows is checked in under 5 seconds. */
class AuditCheckPerfIT extends OperationsTestBase {

    @Autowired AuditCheckService checks;

    // R5: TC-216
    @Test
    void fiftyThousandRowsUnderFiveSeconds() {
        jdbc.sql("""
                DO $$
                DECLARE prev TEXT := repeat('0', 64); h TEXT; t TIMESTAMPTZ := now(); s JSONB := '{"status": "CHECKED_IN", "amount": 3000000}';
                BEGIN
                    FOR i IN 1..50000 LOOP
                        h := audit_log_hash(i, t, 1, 'DORM_STAFF', 'TEST', 'BOOKING', i::text, s, s, 'lý do', prev);
                        INSERT INTO audit_log (id, occurred_at, actor_id, actor_roles, action, target_type, target_id, before_state,
                            after_state, reason, prev_hash, hash)
                        VALUES (i, t, 1, 'DORM_STAFF', 'TEST', 'BOOKING', i::text, s, s, 'lý do', prev, h);
                        prev := h;
                    END LOOP;
                END $$""").update();
        long start = System.nanoTime();
        AuditCheckService.CheckView c = checks.run(null);
        Duration took = Duration.ofNanos(System.nanoTime() - start);
        System.out.println("audit check of 50,000 rows: " + took.toMillis() + " ms");
        assertThat(c.passed()).isTrue();
        assertThat(c.rowCount()).isEqualTo(50_000);
        assertThat(took).isLessThan(Duration.ofSeconds(5));
    }
}
