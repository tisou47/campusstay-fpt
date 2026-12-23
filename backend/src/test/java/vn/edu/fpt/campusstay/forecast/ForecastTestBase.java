package vn.edu.fpt.campusstay.forecast;

import org.junit.jupiter.api.BeforeEach;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Instant;
import java.time.LocalDate;

/** {@link OperationsTestBase} (FALL_2026 ACTIVE, SPRING_2027 OPEN, R4, R2, clock 2026-12-09) and no hand-entered term. */
abstract class ForecastTestBase extends OperationsTestBase {

    @BeforeEach
    void clearPastTerms() {
        jdbc.sql("TRUNCATE past_terms RESTART IDENTITY CASCADE").update();
    }

    /** A booking that checked in on {@code checkIn} (null: never did). */
    protected long stay(long studentId, long bedId, long termId, String status, String checkIn) {
        return jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date)
                        VALUES (?, ?, ?, ?, ?) RETURNING id""")
                .params(studentId, bedId, termId, status, checkIn == null ? null : LocalDate.parse(checkIn))
                .query(Long.class).single();
    }

    /** A room application; a RENEWAL one renews {@code bedId}. */
    protected long application(long studentId, long termId, long roomTypeId, Gender gender, String type, String status, Long bedId) {
        return jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status,
                            renewal_bed_space_id, hold_expires_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(studentId, termId, roomTypeId, gender.name(), type, status, bedId, ts(NOW.plusSeconds(3600)), ts(NOW))
                .query(Long.class).single();
    }

    protected void utilityInvoice(long studentId, long termId, String status, Instant dueAt, Instant paidAt) {
        jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, paid_at, created_at)
                        VALUES (?, ?, 'UTILITY', 100000, CASE WHEN ? = 'PAID' THEN 100000 ELSE 0 END, ?, ?, ?, ?)""")
                .params(studentId, termId, status, status, ts(dueAt), paidAt == null ? null : ts(paidAt), ts(NOW))
                .update();
    }
}
