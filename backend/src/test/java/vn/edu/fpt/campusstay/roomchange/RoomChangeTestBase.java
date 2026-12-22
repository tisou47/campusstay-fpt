package vn.edu.fpt.campusstay.roomchange;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.sql.Timestamp;
import java.time.Duration;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Room-change tests: male R4 rooms 101, 102 and R2 room 201 (pricier) of DOM_A, Fall 2026 running. */
abstract class RoomChangeTestBase extends OperationsTestBase {
    protected static final String ME = "/me/room-changes";
    protected static final String ADMIN = "/admin/room-changes";

    @Autowired protected TransactionTemplate tx;

    protected long room101;
    protected long room102;
    protected long room201;

    @BeforeEach
    void rooms() {
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
        room201 = room(r2, "201", Gender.MALE);
    }

    protected long living(String code, long roomId) {
        long s = student(code, Gender.MALE);
        booking(s, freeBed(roomId), fall, "CHECKED_IN");
        return s;
    }

    protected long freeBed(long roomId) {
        return jdbc.sql("""
                        SELECT b.id FROM bed_spaces b WHERE b.room_id = ? AND NOT EXISTS (SELECT 1 FROM bookings k
                            WHERE k.bed_space_id = b.id AND k.status IN ('ASSIGNED', 'CHECKED_IN', 'OVERSTAY'))
                        ORDER BY b.label LIMIT 1""")
                .param(roomId).query(Long.class).single();
    }

    protected long bookingOf(long studentId) {
        return jdbc.sql("SELECT id FROM bookings WHERE student_id = ? AND status IN ('CHECKED_IN', 'OVERSTAY') AND term_id = ?")
                .params(studentId, fall).query(Long.class).single();
    }

    protected long bedOf(long studentId) {
        return jdbc.sql("SELECT bed_space_id FROM bookings WHERE id = ?").param(bookingOf(studentId)).query(Long.class).single();
    }

    protected static String move(Long wantedType) {
        return "{\"kind\":\"MOVE\",\"reason\":\"Phòng ồn\",\"wantedRoomTypeId\":" + wantedType + "}";
    }

    protected static String swap(String partnerCode) {
        return "{\"kind\":\"SWAP\",\"reason\":\"Gần bạn cùng lớp\",\"partnerStudentCode\":\"" + partnerCode + "\"}";
    }

    protected long send(long studentId, String json) throws Exception {
        return ((Number) read(call(token(studentId), "POST", ME, json).andExpect(status().isCreated()), "$.request.id")).longValue();
    }

    protected long sendMove(long studentId, Long wantedType) throws Exception {
        return send(studentId, move(wantedType));
    }

    protected long invite(long studentId, String partnerCode) throws Exception {
        return send(studentId, swap(partnerCode));
    }

    protected static String path(long id, String action) {
        return ME + "/" + id + "/" + action;
    }

    /** An invitation the partner has accepted: PENDING. */
    protected long acceptedSwap(long studentId, long partnerId) throws Exception {
        String code = jdbc.sql("SELECT student_code FROM students WHERE id = ?").param(partnerId).query(String.class).single();
        long id = invite(studentId, code);
        call(token(partnerId), "POST", path(id, "accept"), null).andExpect(status().isOk());
        return id;
    }

    protected String statusOf(long id) {
        return jdbc.sql("SELECT status FROM room_change_requests WHERE id = ?").param(id).query(String.class).single();
    }

    protected long notifications(long studentId) {
        return count("SELECT count(*) FROM notifications WHERE student_id = ?", studentId);
    }

    protected String lastNotification(long studentId) {
        return jdbc.sql("SELECT title || ' | ' || body FROM notifications WHERE student_id = ? ORDER BY id DESC LIMIT 1")
                .param(studentId).query(String.class).single();
    }

    /** A Spring 2027 renewal of the student's present stay and bed. */
    protected void renewal(long studentId, String status) {
        jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status,
                            renewal_bed_space_id, renewal_from_booking_id, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'RENEWAL', ?, ?, ?, ?, ?)""")
                .params(studentId, spring, r4, status, bedOf(studentId), bookingOf(studentId),
                        ts(clock.instant().plus(Duration.ofDays(1))), ts(clock.instant())).update();
    }

    protected void unpaid(long studentId, Duration dueIn) {
        jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, 'UTILITY', 100000, 0, 'UNPAID', ?, ?)""")
                .params(studentId, fall, ts(clock.instant().plus(dueIn)), ts(clock.instant())).update();
    }

    protected Timestamp now(Duration plus) {
        return ts(clock.instant().plus(plus));
    }
}
