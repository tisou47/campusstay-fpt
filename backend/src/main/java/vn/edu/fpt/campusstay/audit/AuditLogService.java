package vn.edu.fpt.campusstay.audit;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.PageResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads the audit log (slice 15 spec 6.1). Reading it is not itself audited. */
@Service
public class AuditLogService {

    /** {@code actor}: student code or staff email, null for a job. {@code occurredAt}: real time, not the demo clock. */
    public record EntryView(long id, Instant occurredAt, String actor, String actorRoles, String action, String targetType,
                            String targetId, JsonNode before, JsonNode after, String reason) {}

    /** Every field optional. {@code actor}: part of an email or student code. {@code from}/{@code to}: Vietnam days, inclusive. */
    public record Filter(Long id, String action, String targetType, String targetId, String actor, LocalDate from, LocalDate to) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public AuditLogService(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public PageResult<EntryView> search(Filter f, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        Map<String, Object> params = new HashMap<>();
        if (f.id() != null) {
            where.append(" AND a.id = :id");
            params.put("id", f.id());
        }
        if (StringUtils.hasText(f.action())) {
            where.append(" AND a.action = :action");
            params.put("action", f.action());
        }
        if (StringUtils.hasText(f.targetType())) {
            where.append(" AND a.target_type = :type");
            params.put("type", f.targetType());
        }
        if (StringUtils.hasText(f.targetId())) {
            where.append(" AND a.target_id = :target");
            params.put("target", f.targetId().trim());
        }
        if (StringUtils.hasText(f.actor())) {
            where.append(" AND (strpos(lower(u.email), :actor) > 0 OR strpos(lower(s.student_code), :actor) > 0)");
            params.put("actor", f.actor().trim().toLowerCase(Locale.ROOT));
        }
        if (f.from() != null) {
            where.append(" AND a.occurred_at >= :from");
            params.put("from", Timestamp.from(f.from().atStartOfDay(ClockConfig.ZONE).toInstant()));
        }
        if (f.to() != null) {
            where.append(" AND a.occurred_at < :to");
            params.put("to", Timestamp.from(f.to().plusDays(1).atStartOfDay(ClockConfig.ZONE).toInstant()));
        }
        String from = " FROM audit_log a LEFT JOIN users u ON u.id = a.actor_id LEFT JOIN students s ON s.id = u.student_id" + where;
        long total = jdbc.sql("SELECT count(*)" + from).params(params).query(Long.class).single();
        int p = Math.max(page, 0);
        int n = Math.clamp(size, 1, 200);
        List<EntryView> items = jdbc.sql("""
                        SELECT a.id, a.occurred_at, coalesce(s.student_code, u.email) AS actor, a.actor_roles, a.action, a.target_type,
                               a.target_id, a.before_state, a.after_state, a.reason""" + from
                        + " ORDER BY a.id DESC LIMIT " + n + " OFFSET " + (long) p * n)
                .params(params).query((rs, i) -> new EntryView(rs.getLong("id"), rs.getTimestamp("occurred_at").toInstant(),
                        rs.getString("actor"), rs.getString("actor_roles"), rs.getString("action"), rs.getString("target_type"),
                        rs.getString("target_id"), tree(rs.getString("before_state")), tree(rs.getString("after_state")),
                        rs.getString("reason"))).list();
        return new PageResult<>(items, total, p, n);
    }

    private JsonNode tree(String value) {
        return value == null ? null : json.readTree(value);
    }
}
