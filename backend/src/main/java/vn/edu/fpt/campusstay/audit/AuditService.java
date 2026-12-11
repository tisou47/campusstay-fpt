package vn.edu.fpt.campusstay.audit;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.auth.CurrentUser;

import java.util.stream.Collectors;

/**
 * The audit log (slice 13 spec 3.4): one row per sensitive action, written in the caller's transaction so it rolls back
 * with the business change. {@code occurred_at} is real time from the database, never the business clock.
 */
@Service
public class AuditService {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public AuditService(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** {@code before}/{@code after}: any JSON-able value, null for none. The actor is the caller; none for a job. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, AuditTarget target, Object before, Object after, String reason) {
        jdbc.sql("""
                        INSERT INTO audit_log (actor_id, actor_roles, action, target_type, target_id, before_state, after_state, reason)
                        VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?)""")
                .params(CurrentUser.id(), roles(), action, target.type(), target.id(), toJson(before), toJson(after), reason)
                .update();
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
