package vn.edu.fpt.campusstay.audit;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.auth.CurrentUser;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The audit log (slice 13 spec 3.4, slice 15 spec 3): one row per sensitive action, in the caller's transaction so it
 * rolls back with the business change. {@link #record} only captures the row; rows are written just before commit, under
 * one lock taken after every other lock, because many flows audit first and lock more rows later (spec 3.5). JPA flushes
 * after that point, so an audited transaction must write through JdbcClient, not leave changed entities.
 * {@code occurred_at} is real time from the database, never the business clock.
 */
@Service
public class AuditService {

    static final long CHAIN_LOCK_KEY = 15_000_001L;

    private record Row(Long actorId, String roles, String action, AuditTarget target, String before, String after, String reason) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public AuditService(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** {@code before}/{@code after}: any JSON-able value, null for none. The actor is the caller; none for a job. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, AuditTarget target, Object before, Object after, String reason) {
        // The synchronizations belong to the current transaction only: a suspended outer one keeps its own rows.
        Pending pending = TransactionSynchronizationManager.getSynchronizations().stream()
                .filter(Pending.class::isInstance).map(Pending.class::cast).findFirst().orElseGet(() -> {
                    Pending p = new Pending();
                    TransactionSynchronizationManager.registerSynchronization(p);
                    return p;
                });
        pending.rows.add(new Row(CurrentUser.id(), roles(), action, target, toJson(before), toJson(after), reason));
    }

    private class Pending implements TransactionSynchronization {

        private final List<Row> rows = new ArrayList<>();

        @Override
        public void beforeCommit(boolean readOnly) {
            write(rows);
        }
    }

    /** The lock is its own statement, so the next one sees the row the previous holder just committed. */
    private void write(List<Row> rows) {
        jdbc.sql("SELECT 1 FROM (SELECT pg_advisory_xact_lock(?)) AS l").param(CHAIN_LOCK_KEY).query(Integer.class).single();
        for (Row r : rows) {
            // OFFSET 0: the id and the time are computed once, not once per use.
            jdbc.sql("""
                            INSERT INTO audit_log (id, occurred_at, actor_id, actor_roles, action, target_type, target_id,
                                before_state, after_state, reason, prev_hash, hash)
                            SELECT n.*, audit_log_hash(n.id, n.at, n.actor, n.roles, n.action, n.type, n.target, n.before, n.after,
                                n.reason, n.prev)
                            FROM (SELECT nextval(pg_get_serial_sequence('audit_log', 'id')) AS id, clock_timestamp() AS at,
                                         CAST(? AS bigint) AS actor, CAST(? AS text) AS roles, CAST(? AS text) AS action,
                                         CAST(? AS text) AS type, CAST(? AS text) AS target, CAST(? AS jsonb) AS before,
                                         CAST(? AS jsonb) AS after, CAST(? AS text) AS reason,
                                         coalesce((SELECT hash::text FROM audit_log ORDER BY id DESC LIMIT 1), repeat('0', 64)) AS prev
                                  OFFSET 0) n""")
                    .params(r.actorId(), r.roles(), r.action(), r.target().type(), r.target().id(), r.before(), r.after(), r.reason())
                    .update();
        }
    }

    private String toJson(Object value) {
        return value == null ? null : json.writeValueAsString(value);
    }

    private static String roles() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return null;
        }
        String roles = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5)).sorted().collect(Collectors.joining(","));
        return roles.isEmpty() ? null : roles;
    }
}
