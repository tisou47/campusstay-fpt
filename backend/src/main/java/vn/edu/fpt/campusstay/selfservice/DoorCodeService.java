package vn.edu.fpt.campusstay.selfservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Room door codes (slice 13 spec 3). Stored encrypted; the code itself never reaches the audit log, a notification, an
 * email or a log line. A student sees it only while CHECKED_IN in the room; staff never read it back (plan ruling 5).
 */
@Service
public class DoorCodeService {

    public record DoorCodeView(String code, String message) {}

    public record DoorCodeStatus(boolean hasCode, Instant updatedAt, String updatedByName) {}

    static final String NO_CODE = "Liên hệ nhân viên để nhận mã";

    private static final Pattern CODE = Pattern.compile("^\\d{4,8}$");
    private static final Logger log = LoggerFactory.getLogger(DoorCodeService.class);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final DoorCodeCipher cipher;
    private final AuditService audit;
    private final StaffTaskService tasks;
    private final NotificationService notifications;

    public DoorCodeService(JdbcClient jdbc, Clock clock, DoorCodeCipher cipher, AuditService audit, StaffTaskService tasks,
                           NotificationService notifications) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.cipher = cipher;
        this.audit = audit;
        this.tasks = tasks;
        this.notifications = notifications;
    }

    @Transactional
    public void set(long roomId, String code) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_DOOR_CODE", "Mã cửa phải gồm 4–8 chữ số");
        }
        record Room(String doorCodeEnc, String label) {}
        Room room = jdbc.sql("""
                        SELECT r.door_code_enc, bu.code || '-' || r.room_number AS label
                        FROM rooms r JOIN buildings bu ON bu.id = r.building_id WHERE r.id = ? FOR UPDATE OF r""")
                .param(roomId).query(Room.class).optional().orElseThrow(BusinessException::notFound);
        jdbc.sql("UPDATE rooms SET door_code_enc = ?, door_code_updated_at = ?, door_code_updated_by = ? WHERE id = ?")
                .params(cipher.encrypt(code), Timestamp.from(clock.instant()), CurrentUser.id(), roomId).update();
        audit.record("DOOR_CODE_SET", AuditTarget.room(roomId), Map.of("hadCode", room.doorCodeEnc() != null),
                Map.of("changed", true), null);
        tasks.markDoorCodeChanged(roomId);
        List<Long> staying = jdbc.sql("""
                        SELECT DISTINCT bk.student_id FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                        WHERE bs.room_id = ? AND bk.status = 'CHECKED_IN'""")
                .param(roomId).query(Long.class).list();
        for (long studentId : staying) {
            notifications.notify(studentId, "Mã cửa phòng đã đổi",
                    "Mã cửa phòng " + room.label() + " vừa được nhân viên đổi. Mở ứng dụng CampusStay để xem mã mới.");
        }
    }

    /** Spec 3.3: the code of the room the student is CHECKED_IN in (latest term if several); 403 otherwise. */
    @Transactional
    public DoorCodeView forStudent(long studentId) {
        record Stay(long roomId, String doorCodeEnc) {}
        Stay stay = jdbc.sql("""
                        SELECT r.id AS room_id, r.door_code_enc FROM bookings bk
                        JOIN academic_terms t ON t.id = bk.term_id JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                        JOIN rooms r ON r.id = bs.room_id
                        WHERE bk.student_id = ? AND bk.status = 'CHECKED_IN' ORDER BY t.start_date DESC, bk.id DESC LIMIT 1""")
                .param(studentId).query(Stay.class).optional()
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "DOOR_CODE_HIDDEN",
                        "Bạn không còn ở phòng nào nên không xem được mã cửa"));
        String code = null;
        if (stay.doorCodeEnc() != null) {
            try {
                code = cipher.decrypt(stay.doorCodeEnc());
            } catch (IllegalStateException e) {
                // DOOR_CODE_KEY rotated (TRIEN-KHAI mục 5): staff must enter the code again.
                log.warn("Door code of room {} cannot be decrypted with the current key", stay.roomId());
            }
        }
        audit.record("DOOR_CODE_VIEW", AuditTarget.room(stay.roomId()), null, Map.of("shown", code != null), null);
        return new DoorCodeView(code, code == null ? NO_CODE : null);
    }

    @Transactional(readOnly = true)
    public DoorCodeStatus status(long roomId) {
        return jdbc.sql("""
                        SELECT r.door_code_enc IS NOT NULL AS has_code, r.door_code_updated_at AS updated_at,
                               u.email AS updated_by_name
                        FROM rooms r LEFT JOIN users u ON u.id = r.door_code_updated_by WHERE r.id = ?""")
                .param(roomId).query(DoorCodeStatus.class).optional().orElseThrow(BusinessException::notFound);
    }
}
