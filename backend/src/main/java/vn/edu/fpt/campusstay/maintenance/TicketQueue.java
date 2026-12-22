package vn.edu.fpt.campusstay.maintenance;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.staffing.StaffRoster;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every change of who holds tickets in bulk (spec nhan-vien-theo-khu 5.3, 5.4): the automatic assignment, sending
 * tickets back to the queue, and moving them to someone else. Always the {@code users} row first, the ticket after, so
 * an account lock and an assignment never deadlock and never leave a ticket with a locked account.
 */
@Service
public class TicketQueue {

    /** The roles that hold tickets; who the automatic assignment and a manual one may pick. */
    private static final String DORM = "ARRAY['DORM_STAFF', 'DORM_MANAGER']::text[]";
    /** Who may still work a ticket that comes back (decision 5): the dorm roles, or an admin who took one. */
    private static final String WORKING = "ARRAY['DORM_STAFF', 'DORM_MANAGER', 'SUPER_ADMIN']::text[]";

    private record Waiting(long id, long buildingId) {}

    private record Held(long id, String status) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final StaffRoster roster;

    public TicketQueue(JdbcClient jdbc, Clock clock, AuditService audit, StaffRoster roster) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.roster = roster;
    }

    /**
     * Each OPEN ticket nobody holds goes to someone of its building on duty at {@code now} who holds the fewest unfinished
     * tickets, then the lowest id; urgent first, then the oldest. It stays OPEN and nobody is told (5.3.4). Returns how many.
     */
    @Transactional
    public int assignWaiting(Instant now) {
        List<Waiting> waiting = jdbc.sql("""
                        SELECT m.id, r.building_id FROM maintenance_requests m JOIN rooms r ON r.id = m.room_id
                        WHERE m.status = 'OPEN' AND m.assignee_id IS NULL
                          AND EXISTS (SELECT 1 FROM staff_buildings sb WHERE sb.building_id = r.building_id)
                        ORDER BY m.urgency = 'URGENT' DESC, m.created_at, m.id""")
                .query(Waiting.class).list();
        Map<Long, Boolean> onDuty = new HashMap<>();
        int assigned = 0;
        for (Waiting w : waiting) {
            Long[] named = jdbc.sql("SELECT user_id FROM staff_buildings WHERE building_id = ?").param(w.buildingId())
                    .query(Long.class).list().toArray(Long[]::new);
            // An account being changed right now is skipped; the next minute looks again.
            Long[] locked = jdbc.sql("SELECT id FROM users WHERE id = ANY (?) AND enabled AND student_id IS NULL AND roles && " + DORM
                            + " ORDER BY id FOR SHARE SKIP LOCKED")
                    .param(named).query(Long.class).list().toArray(Long[]::new);
            // Read again in a statement of its own: one that also locked would keep the buildings as they were before the lock.
            Optional<Long> pick = jdbc.sql("SELECT user_id FROM staff_buildings WHERE building_id = ? AND user_id = ANY (?)")
                    .params(w.buildingId(), locked).query(Long.class).list().stream()
                    .filter(u -> onDuty.computeIfAbsent(u, id -> roster.onDuty(id, now)))
                    .min(Comparator.comparingLong(this::held).thenComparingLong(u -> u));
            if (pick.isEmpty() || jdbc.sql("""
                            SELECT id FROM maintenance_requests WHERE id = ? AND status = 'OPEN' AND assignee_id IS NULL
                            FOR UPDATE SKIP LOCKED""")
                    .param(w.id()).query(Long.class).optional().isEmpty()) {
                continue;
            }
            jdbc.sql("UPDATE maintenance_requests SET assignee_id = ? WHERE id = ?").params(pick.get(), w.id()).update();
            event(w.id(), "AUTO_ASSIGNED", email(pick.get()));
            audit.record("MAINTENANCE_AUTO_ASSIGNED", AuditTarget.maintenance(w.id()), Map.of("status", "OPEN"),
                    Map.of("status", "OPEN", "assigneeId", pick.get()), null);
            assigned++;
        }
        return assigned;
    }

    /**
     * {@code userId}'s unfinished tickets (OPEN, IN_PROGRESS) of {@code buildingId}, or of every building when null, back to
     * OPEN with nobody holding them. The caller holds {@code userId}'s row; the student is not told (decision 7).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int release(long userId, Long buildingId) {
        List<Held> held = jdbc.sql("""
                        SELECT m.id, m.status FROM maintenance_requests m JOIN rooms r ON r.id = m.room_id
                        WHERE m.assignee_id = ? AND m.status IN ('OPEN', 'IN_PROGRESS') AND (CAST(? AS bigint) IS NULL OR r.building_id = ?)
                        ORDER BY m.id FOR UPDATE OF m""")
                .params(userId, buildingId, buildingId).query(Held.class).list();
        for (Held h : held) {
            backToQueue(h.id(), h.status(), userId);
        }
        return held.size();
    }

    /**
     * Quản lý: all of {@code fromUserId}'s unfinished tickets to {@code toUserId}, keeping their status, or back to the
     * queue when null; all or none. {@code fromUserId} may be locked already.
     */
    @Transactional
    public int transfer(long fromUserId, Long toUserId) {
        if (!CurrentUser.hasRole(Role.DORM_MANAGER) && !CurrentUser.hasRole(Role.SUPER_ADMIN)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này");
        }
        if (jdbc.sql("SELECT count(*) FROM users WHERE id = ? AND student_id IS NULL AND roles && " + DORM)
                .param(fromUserId).query(Long.class).single() == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy cán bộ hoặc quản lý KTX này");
        }
        if (toUserId == null) {
            jdbc.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(fromUserId).query(Long.class).single();
            return release(fromUserId, null);
        }
        Optional<String> to = toUserId == fromUserId ? Optional.empty() : lockHolder(toUserId);
        if (to.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_ASSIGNEE",
                    "Chỉ chuyển được cho một cán bộ hoặc quản lý KTX khác đang hoạt động");
        }
        List<Held> held = jdbc.sql("""
                        SELECT id, status FROM maintenance_requests WHERE assignee_id = ? AND status IN ('OPEN', 'IN_PROGRESS')
                        ORDER BY id FOR UPDATE""")
                .param(fromUserId).query(Held.class).list();
        for (Held h : held) {
            jdbc.sql("UPDATE maintenance_requests SET assignee_id = ? WHERE id = ?").params(toUserId, h.id()).update();
            event(h.id(), "ASSIGNED", to.get());
            audit.record("MAINTENANCE_ASSIGNED", AuditTarget.maintenance(h.id()), Map.of("status", h.status(), "assigneeId", fromUserId),
                    Map.of("status", h.status(), "assigneeId", toUserId), null);
        }
        return held.size();
    }

    /** The email of an enabled dorm staff or manager, their row share-locked before any ticket; empty for anyone else. */
    Optional<String> lockHolder(long userId) {
        return jdbc.sql("SELECT email FROM users WHERE id = ? AND enabled AND student_id IS NULL AND roles && " + DORM + " FOR SHARE")
                .param(userId).query(String.class).optional();
    }

    /** {@code userId} may still work a ticket (decision 5); their row share-locked before any ticket. */
    boolean lockWorking(long userId) {
        return jdbc.sql("SELECT id FROM users WHERE id = ? AND enabled AND student_id IS NULL AND roles && " + WORKING + " FOR SHARE")
                .param(userId).query(Long.class).optional().isPresent();
    }

    /** One locked ticket in {@code status} back to OPEN, nobody holding it. */
    void backToQueue(long id, String status, long holder) {
        jdbc.sql("UPDATE maintenance_requests SET status = 'OPEN', assignee_id = NULL WHERE id = ?").param(id).update();
        event(id, "RELEASED", email(holder));
        audit.record("MAINTENANCE_RELEASED", AuditTarget.maintenance(id), Map.of("status", status, "assigneeId", holder),
                Map.of("status", "OPEN"), null);
    }

    private long held(long userId) {
        return jdbc.sql("SELECT count(*) FROM maintenance_requests WHERE assignee_id = ? AND status IN ('OPEN', 'IN_PROGRESS')")
                .param(userId).query(Long.class).single();
    }

    private String email(long userId) {
        return jdbc.sql("SELECT email FROM users WHERE id = ?").param(userId).query(String.class).single();
    }

    private void event(long requestId, String kind, String note) {
        jdbc.sql("INSERT INTO maintenance_request_events (request_id, at, actor_id, kind, note) VALUES (?, ?, ?, ?, ?)")
                .params(requestId, Timestamp.from(clock.instant()), CurrentUser.id(), kind, note).update();
    }
}
