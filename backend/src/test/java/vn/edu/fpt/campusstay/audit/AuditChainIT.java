package vn.edu.fpt.campusstay.audit;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Slice 15 spec 3: the hash chain, append-only triggers, and writing just before commit. */
class AuditChainIT extends OperationsTestBase {

    static final String ZEROS = "0".repeat(64);

    @Autowired AuditService audit;
    @Autowired TransactionTemplate tx;
    @Autowired DataSource dataSource;

    record Row(long id, String targetId, String prevHash, String hash, String expected) {}

    List<Row> rows(String table) {
        return jdbc.sql("""
                        SELECT id, target_id, prev_hash, hash, audit_log_hash(id, occurred_at, actor_id, actor_roles, action,
                            target_type, target_id, before_state, after_state, reason, prev_hash) AS expected
                        FROM %s ORDER BY id""".formatted(table)).query(Row.class).list();
    }

    void assertChain(List<Row> rows) {
        String prev = ZEROS;
        for (Row r : rows) {
            assertThat(r.prevHash()).as("prev_hash of " + r.id()).isEqualTo(prev);
            assertThat(r.hash()).as("hash of " + r.id()).isEqualTo(r.expected());
            prev = r.hash();
        }
    }

    void write(long... bookings) {
        tx.executeWithoutResult(s -> {
            for (long b : bookings) {
                audit.record("TEST", AuditTarget.booking(b), null, Map.of("b", b), "lý do");
            }
        });
    }

    // R5: TC-126
    @Test
    void updateDeleteTruncateRejected() {
        write(1);
        for (String sql : new String[] {"UPDATE audit_log SET reason = 'x'", "DELETE FROM audit_log", "TRUNCATE audit_log"}) {
            assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("chỉ được thêm");
        }
        assertThat(jdbc.sql("SELECT reason FROM audit_log").query(String.class).single()).isEqualTo("lý do");
    }

    @Test
    void rowsLinked() {
        write(1, 2);
        write(3);
        List<Row> rows = rows("audit_log");
        assertThat(rows).extracting(Row::targetId).containsExactly("1", "2", "3");
        assertChain(rows);
    }

    @Test
    void actorCapturedAtCall() {
        Map<String, Object> state = new HashMap<>(Map.of("v", "trước"));
        try {
            tx.executeWithoutResult(s -> {
                Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("77").build();
                SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, null, "ROLE_DORM_STAFF"));
                audit.record("TEST", AuditTarget.booking(1), null, state, null);
                SecurityContextHolder.clearContext();
                state.put("v", "sau");
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
        assertThat(jdbc.sql("SELECT actor_id || ' ' || actor_roles || ' ' || (after_state->>'v') FROM audit_log")
                .query(String.class).single()).isEqualTo("77 DORM_STAFF trước");
    }

    @Test
    void rolledBackLeavesNothing() {
        tx.executeWithoutResult(s -> {
            audit.record("TEST", AuditTarget.booking(1), null, null, null);
            s.setRollbackOnly();
        });
        write(2);
        assertThat(rows("audit_log")).extracting(Row::targetId).containsExactly("2");
        assertChain(rows("audit_log"));
    }

    @Test
    void auditFailureRollsBackBusiness() {
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            jdbc.sql("UPDATE system_settings SET value = '99' WHERE key = 'HOLD_HOURS'").update();
            audit.record("X".repeat(41), AuditTarget.booking(1), null, null, null);
        })).isInstanceOf(DataAccessException.class);
        assertThat(jdbc.sql("SELECT value FROM system_settings WHERE key = 'HOLD_HOURS'").query(String.class).single())
                .isEqualTo("24");
        assertThat(rows("audit_log")).isEmpty();
    }

    @Test
    void twentyWritersOneChain() throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(20)) {
            List<Future<?>> all = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                long n = i;
                all.add(pool.submit(() -> {
                    go.await();
                    write(n, n);
                    return null;
                }));
            }
            go.countDown();
            for (Future<?> f : all) {
                f.get(30, TimeUnit.SECONDS);
            }
        }
        List<Row> rows = rows("audit_log");
        assertThat(rows).hasSize(40);
        assertThat(rows).extracting(Row::prevHash).doesNotHaveDuplicates();
        assertChain(rows);
    }

    /** Spec 3.5: A audits, then locks row X; B holds X, then audits. Taking the audit lock inside record() deadlocks. */
    @Test
    void auditThenRowLockDoesNotDeadlock() throws Exception {
        long x = room(r4, "101", Gender.MALE);
        CountDownLatch aRecorded = new CountDownLatch(1);
        CountDownLatch bHoldsX = new CountDownLatch(1);
        String lockX = "SELECT id FROM rooms WHERE id = ? FOR UPDATE";
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> a = pool.submit(() -> tx.executeWithoutResult(s -> {
                audit.record("TEST", AuditTarget.room(1), null, null, null);
                aRecorded.countDown();
                await(bHoldsX);
                jdbc.sql(lockX).param(x).query(Long.class).single();
            }));
            Future<?> b = pool.submit(() -> tx.executeWithoutResult(s -> {
                await(aRecorded);
                jdbc.sql(lockX).param(x).query(Long.class).single();
                bHoldsX.countDown();
                audit.record("TEST", AuditTarget.room(2), null, null, null);
            }));
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
        }
        assertThat(rows("audit_log")).hasSize(2);
        assertChain(rows("audit_log"));
    }

    static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Spec 3.3: rows written before V16 keep their content and join the chain. */
    @Test
    void upgradeFromV15KeepsRows() {
        jdbc.sql("DROP SCHEMA IF EXISTS audit_upgrade CASCADE").update();
        var flyway = Flyway.configure().dataSource(dataSource).schemas("audit_upgrade").locations("classpath:db/migration");
        flyway.target("15").load().migrate();
        jdbc.sql("""
                INSERT INTO audit_upgrade.audit_log (actor_id, actor_roles, action, target_type, target_id, before_state, after_state, reason)
                VALUES (5, 'DORM_MANAGER', 'SETTING_UPDATE', 'SETTING', 'HOLD_HOURS', '{"value": "24"}', '{"value": "12"}', NULL),
                       (NULL, NULL, 'INSPECTION_AUTO', 'INSPECTION', '1', NULL, '{"bookingId": 1}', NULL),
                       (6, 'DORM_MANAGER', 'REFUND_MARKED', 'REFUND', '2', NULL, NULL, 'Đã chuyển khoản')""").update();
        String content = """
                SELECT string_agg(concat_ws('|', id, occurred_at, actor_id, actor_roles, action, target_type, target_id,
                    before_state, after_state, reason), E'\\n' ORDER BY id) FROM audit_upgrade.audit_log""";
        String before = jdbc.sql(content).query(String.class).single();
        flyway.target("latest").load().migrate();
        assertThat(jdbc.sql(content).query(String.class).single()).isEqualTo(before);
        List<Row> rows = rows("audit_upgrade.audit_log");
        assertThat(rows).hasSize(3);
        assertChain(rows);
        jdbc.sql("DROP SCHEMA audit_upgrade CASCADE").update();
    }
}
