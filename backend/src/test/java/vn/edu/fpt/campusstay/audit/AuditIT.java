package vn.edu.fpt.campusstay.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 3.4: the first audit log (no hash chain yet). */
class AuditIT extends OperationsTestBase {

    @Autowired AuditService audit;
    @Autowired TransactionTemplate tx;

    Map<String, Object> only(String action) {
        return jdbc.sql("""
                        SELECT actor_id, actor_roles, target_type, target_id, before_state->>'value' AS before_value,
                               after_state->>'value' AS after_value, occurred_at FROM audit_log WHERE action = ?""")
                .param(action).query().singleRow();
    }

    @Test
    void settingChangeAudited() throws Exception {
        call(manager, "PUT", "/admin/settings", "{\"HOLD_HOURS\":12}").andExpect(status().isOk());
        Map<String, Object> row = only("SETTING_UPDATE");
        assertThat(row).containsEntry("target_type", "SETTING").containsEntry("target_id", "HOLD_HOURS")
                .containsEntry("before_value", "24").containsEntry("after_value", "12");
        assertThat(row.get("actor_id")).isNotNull();
        assertThat((String) row.get("actor_roles")).contains("DORM_MANAGER");
    }

    @Test
    void refundMarkAudited() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long b = booking(s, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_OUT");
        long refundId = jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, 'DEPOSIT', 500000, 'Hoàn cọc', now()) RETURNING id""")
                .params(s, b).query(Long.class).single();
        call(accountant, "POST", "/admin/refunds/" + refundId + "/refund",
                "{\"refundedOn\":\"2026-12-09\",\"reference\":\"FT123\"}").andExpect(status().isOk());
        Map<String, Object> row = only("REFUND_MARKED");
        assertThat(row).containsEntry("target_type", "REFUND").containsEntry("target_id", String.valueOf(refundId));
        assertThat((String) row.get("actor_roles")).contains("ACCOUNTANT");
    }

    @Test
    void rolledBackWithBusiness() {
        tx.executeWithoutResult(status -> {
            audit.record("TEST", AuditTarget.booking(1), null, Map.of("a", 1), null);
            status.setRollbackOnly();
        });
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'TEST'")).isZero();
    }

    @Test
    void occurredAtIsRealTime() {
        clock.set(NOW.plus(Duration.ofDays(30)));
        tx.executeWithoutResult(status -> audit.record("TEST", AuditTarget.room(1), null, null, "lý do"));
        Instant at = ((java.sql.Timestamp) only("TEST").get("occurred_at")).toInstant();
        assertThat(Duration.between(at, Instant.now()).abs()).isLessThan(Duration.ofMinutes(1));
        assertThat(only("TEST").get("actor_id")).isNull();
    }
}
