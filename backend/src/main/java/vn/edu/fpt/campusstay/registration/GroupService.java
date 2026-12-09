package vn.edu.fpt.campusstay.registration;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Roommate groups: a wish to share a room (slice 6 tries to honour it). Members are the applications linked to the
 * group; callers run inside the registration transaction that already holds the needed locks.
 */
@Service
class GroupService {

    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0 O 1 I
    static final int CODE_LENGTH = 6;

    public record Member(String studentCode, String fullName, boolean leader, ApplicationStatus status) {}

    public record GroupView(String code, boolean leader, List<Member> members) {}

    private record Group(long id, long termId, long roomTypeId, Gender gender, long leaderStudentId, int capacity) {}

    private final JdbcClient jdbc;
    private final GroupCodeGuard guard;
    private final SecureRandom random = new SecureRandom();

    GroupService(JdbcClient jdbc, GroupCodeGuard guard) {
        this.jdbc = jdbc;
        this.guard = guard;
    }

    /** Resolves a typed code before anything is written. Unknown codes count towards the guessing limit. */
    long findByCode(long studentId, String code) {
        guard.checkLimit(studentId);
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        Optional<Long> id = jdbc.sql("SELECT id FROM roommate_groups WHERE code = ?").param(normalized)
                .query(Long.class).optional();
        if (id.isEmpty()) {
            guard.recordFailure(studentId);
            throw new BusinessException(HttpStatus.NOT_FOUND, "GROUP_NOT_FOUND", "Không tìm thấy nhóm có mã " + normalized);
        }
        return id.get();
    }

    /** New group led by the application's student, with that application as its first member. */
    void create(RegistrationService.App app, Instant now) {
        Long groupId = null;
        while (groupId == null) { // 32^6 codes: a collision is rare, a retry is enough
            groupId = jdbc.sql("""
                            INSERT INTO roommate_groups (code, term_id, room_type_id, gender, leader_student_id)
                            VALUES (?, ?, ?, ?, ?) ON CONFLICT (code) DO NOTHING RETURNING id""")
                    .params(newCode(), app.termId(), app.roomTypeId(), app.gender().name(), app.studentId())
                    .query(Long.class).optional().orElse(null);
        }
        link(app.id(), groupId, now);
    }

    /** Same term, room type and gender; members (counting the newcomer) never exceed the room type's capacity. */
    void join(RegistrationService.App app, long groupId, Instant now) {
        // The code was resolved before this transaction: the group may have emptied and been deleted since.
        Group g = jdbc.sql(LOCK).param(groupId).query(Group.class).optional()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "GROUP_NOT_FOUND", "Nhóm này không còn tồn tại"));
        if (g.termId() != app.termId() || g.roomTypeId() != app.roomTypeId() || g.gender() != app.gender()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "GROUP_MISMATCH",
                    "Nhóm này thuộc kỳ, loại phòng hoặc giới tính khác với đơn của bạn");
        }
        long members = jdbc.sql("""
                        SELECT count(*) FROM room_applications
                        WHERE group_id = ? AND (status IN ('PAID_WAITING_ALLOCATION', 'ALLOCATED')
                            OR (status = 'PENDING_PAYMENT' AND hold_expires_at > ?))""")
                .params(groupId, Timestamp.from(now)).query(Long.class).single();
        if (members + 1 > g.capacity()) {
            throw new BusinessException(HttpStatus.CONFLICT, "GROUP_FULL",
                    "Nhóm đã đủ " + g.capacity() + " người, bằng sức chứa của loại phòng");
        }
        link(app.id(), groupId, now);
    }

    /**
     * Unlinks the application; an empty group is deleted. A leaving leader hands over to the earliest member still
     * active and within its hold (spec slice 5 §6.3); only lapsed ones left, the earliest of them leads until the
     * expiry job unlinks them and the last one out deletes the group. Never writes another member's row: those are
     * locked application-first everywhere else, and taking them here, after the group row, would deadlock.
     */
    void leave(RegistrationService.App app, Instant now) {
        if (app.groupId() == null) {
            return;
        }
        Group g = lock(app.groupId());
        jdbc.sql("UPDATE room_applications SET group_id = NULL, group_joined_at = NULL, updated_at = now() WHERE id = ?")
                .param(app.id()).update();
        List<Long> remaining = jdbc.sql("""
                        SELECT student_id FROM room_applications WHERE group_id = ?
                        ORDER BY (status IN ('PAID_WAITING_ALLOCATION', 'ALLOCATED')
                                  OR status = 'PENDING_PAYMENT' AND hold_expires_at > ?) DESC, group_joined_at, id""")
                .params(g.id(), Timestamp.from(now)).query(Long.class).list();
        if (remaining.isEmpty()) {
            jdbc.sql("DELETE FROM roommate_groups WHERE id = ?").param(g.id()).update();
        } else if (g.leaderStudentId() == app.studentId()) {
            jdbc.sql("UPDATE roommate_groups SET leader_student_id = ? WHERE id = ?").params(remaining.getFirst(), g.id()).update();
        }
    }

    /** Only ever called for the viewer's own application's group, so outsiders never reach it. */
    GroupView view(long groupId, long viewerStudentId, Instant now) {
        Group g = jdbc.sql("""
                        SELECT g.id, g.term_id, g.room_type_id, g.gender, g.leader_student_id, rt.capacity
                        FROM roommate_groups g JOIN room_types rt ON rt.id = g.room_type_id WHERE g.id = ?""")
                .param(groupId).query(Group.class).single();
        String code = jdbc.sql("SELECT code FROM roommate_groups WHERE id = ?").param(groupId).query(String.class).single();
        List<Member> members = jdbc.sql("""
                        SELECT s.student_code, s.full_name, s.id = :leader AS leader,
                               CASE WHEN a.status = 'PENDING_PAYMENT' AND a.hold_expires_at <= :now THEN 'EXPIRED'
                                    ELSE a.status END AS status
                        FROM room_applications a JOIN students s ON s.id = a.student_id
                        WHERE a.group_id = :group ORDER BY a.group_joined_at, a.id""")
                .param("leader", g.leaderStudentId()).param("now", Timestamp.from(now)).param("group", groupId)
                .query(Member.class).list();
        return new GroupView(code, g.leaderStudentId() == viewerStudentId, members);
    }

    private static final String LOCK = """
            SELECT g.id, g.term_id, g.room_type_id, g.gender, g.leader_student_id, rt.capacity
            FROM roommate_groups g JOIN room_types rt ON rt.id = g.room_type_id
            WHERE g.id = ? FOR UPDATE OF g""";

    /** For a group a linked application keeps alive (its foreign key prevents the delete). */
    /** Takes the application's group row lock, if it has a group. */
    void lockOf(RegistrationService.App app) {
        if (app.groupId() != null) {
            lock(app.groupId());
        }
    }

    private Group lock(long groupId) {
        return jdbc.sql(LOCK).param(groupId).query(Group.class).single();
    }

    private void link(long appId, long groupId, Instant now) {
        jdbc.sql("UPDATE room_applications SET group_id = ?, group_joined_at = ?, updated_at = now() WHERE id = ?")
                .params(groupId, Timestamp.from(now), appId).update();
    }

    private String newCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
