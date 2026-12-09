package vn.edu.fpt.campusstay.utility;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads what a utility period needs (spec slice 8 §4). */
@Component
class UtilityLoader {

    /** A stay touching the month. {@code out}: the effective check-out, null while still living there. */
    record StayRow(long bookingId, long studentId, long roomId, long termId, LocalDate checkIn, LocalDate checkOut) {}

    private final JdbcClient jdbc;

    UtilityLoader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stays that were ever checked in and overlap the month (ruling 4). A same-bed rollover runs on until its
     * successor's check-in, so a renewer's nights never break between terms (ruling 3).
     */
    List<StayRow> stays(YearMonth month) {
        return jdbc.sql("""
                        SELECT booking_id, student_id, room_id, term_id, check_in, check_out FROM (
                            SELECT b.id AS booking_id, b.student_id, bs.room_id, b.term_id, b.check_in_date AS check_in,
                                   CASE WHEN nb.check_in_date > b.check_out_date THEN nb.check_in_date
                                        ELSE b.check_out_date END AS check_out
                            FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id
                            LEFT JOIN bookings nb ON b.status = 'CHECKED_OUT' AND nb.previous_booking_id = b.id
                                 AND nb.bed_space_id = b.bed_space_id AND nb.check_in_date IS NOT NULL
                            WHERE b.check_in_date IS NOT NULL AND b.status IN ('CHECKED_IN', 'CHECKED_OUT', 'TRANSFERRED')
                              AND b.check_in_date < :next) x
                        WHERE check_out IS NULL OR check_out > :first
                        ORDER BY room_id, booking_id""")
                .param("first", month.atDay(1)).param("next", month.plusMonths(1).atDay(1))
                .query(StayRow.class).list();
    }

    /** Room id → nights in the month, rooms with none left out. */
    Map<Long, Long> nightsByRoom(YearMonth month) {
        Map<Long, Long> out = new HashMap<>();
        for (StayRow s : stays(month)) {
            long n = UtilitySplit.nights(s.checkIn(), s.checkOut(), month);
            if (n > 0) {
                out.merge(s.roomId(), n, Long::sum);
            }
        }
        return out;
    }
}
