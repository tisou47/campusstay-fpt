package vn.edu.fpt.campusstay.allocation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.fpt.campusstay.registration.BookingStatuses;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Where a student lives in a term and with whom (spec slice 6 §7.1). Roommates show name, MSSV, cohort and major only:
 * never survey answers or scores (senior ruling 5). Also feeds the result email.
 */
@Service
public class MyRoomService {

    public enum Status { ALLOCATED, WAITING, NONE }

    public record Roommate(String fullName, String studentCode, String cohort, String major) {}

    public record MyRoom(Long termId, String termName, Status status, String buildingName, String roomNumber,
                         Integer floor, String bedLabel, String roomTypeName, List<Roommate> roommates,
                         String bookingStatus, LocalDate checkInDate, List<Stay> history) {}

    /** One booking of the student in the term, oldest first: transfers show as a chain (slice 7). */
    public record Stay(long bookingId, String room, String status, LocalDate checkInDate, LocalDate checkOutDate,
                       String note) {}

    record Placed(long studentId, String email, String fullName, long termId, String termName, String buildingName,
                  String roomNumber, String bedLabel, long roomId) {}

    private static final String PLACED = """
            SELECT bk.student_id, s.email, s.full_name, t.id AS term_id, t.name AS term_name, bu.name AS building_name,
                   r.room_number, bs.label AS bed_label, r.id AS room_id, r.floor, rt.name AS room_type_name,
                   bk.status, bk.check_in_date
            FROM bookings bk JOIN students s ON s.id = bk.student_id JOIN academic_terms t ON t.id = bk.term_id
            JOIN bed_spaces bs ON bs.id = bk.bed_space_id JOIN rooms r ON r.id = bs.room_id
            JOIN buildings bu ON bu.id = r.building_id JOIN room_types rt ON rt.id = r.room_type_id
            WHERE bk.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
            )""";

    private final JdbcClient jdbc;

    public MyRoomService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** {@code termId} null: the term the student lives in now, else the latest one with a booking or a paid
     *  application (a renewal books the next term while the student still lives in this one). The row mapper queries again: without one transaction that takes a second connection, and a full pool hangs. */
    @Transactional(readOnly = true)
    public MyRoom myRoom(long studentId, Long termId) {
        Long term = termId != null ? termId : jdbc.sql("""
                        SELECT t.id FROM academic_terms t
                        WHERE EXISTS (SELECT 1 FROM bookings b WHERE b.term_id = t.id AND b.student_id = :s
                                          AND b.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                                          ))
                           OR EXISTS (SELECT 1 FROM room_applications a WHERE a.term_id = t.id AND a.student_id = :s
                                          AND a.status = 'PAID_WAITING_ALLOCATION')
                        ORDER BY EXISTS (SELECT 1 FROM bookings b WHERE b.term_id = t.id AND b.student_id = :s
                                             AND b.status IN ('CHECKED_IN', 'OVERSTAY')) DESC, t.start_date DESC
                        LIMIT 1""")
                .param("s", studentId).query(Long.class).optional().orElse(null);
        if (term == null) {
            return new MyRoom(null, null, Status.NONE, null, null, null, null, null, List.of(), null, null, List.of());
        }
        String termName = jdbc.sql("SELECT name FROM academic_terms WHERE id = ?").param(term).query(String.class)
                .optional().orElse(null);
        Optional<MyRoom> placed = jdbc.sql(PLACED + " AND bk.student_id = ? AND bk.term_id = ? ORDER BY bk.id DESC LIMIT 1")
                .params(studentId, term)
                .query((rs, i) -> new MyRoom(rs.getLong("term_id"), rs.getString("term_name"), Status.ALLOCATED,
                        rs.getString("building_name"), rs.getString("room_number"), rs.getInt("floor"),
                        rs.getString("bed_label"), rs.getString("room_type_name"),
                        roommates(rs.getLong("room_id"), rs.getLong("term_id"), studentId), rs.getString("status"),
                        rs.getObject("check_in_date", LocalDate.class), history(studentId, term)))
                .optional();
        if (placed.isPresent()) {
            return placed.get();
        }
        boolean waiting = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_applications WHERE student_id = ? AND term_id = ?
                                           AND status = 'PAID_WAITING_ALLOCATION')""")
                .params(studentId, term).query(Boolean.class).single();
        return new MyRoom(term, termName, waiting ? Status.WAITING : Status.NONE, null, null, null, null, null, List.of(),
                null, null, history(studentId, term));
    }

    /** The booking an application got, for the result email. */
    Optional<Placed> placedByApplication(long applicationId) {
        return jdbc.sql(PLACED + " AND bk.application_id = ? ORDER BY bk.id DESC LIMIT 1").param(applicationId)
                .query(Placed.class).optional();
    }

    private List<Stay> history(long studentId, long termId) {
        return jdbc.sql("""
                        SELECT bk.id AS booking_id, bu.code || '-' || r.room_number || ' / ' || bs.label AS room, bk.status,
                               bk.check_in_date, bk.check_out_date, bk.note
                        FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id JOIN rooms r ON r.id = bs.room_id
                        JOIN buildings bu ON bu.id = r.building_id
                        WHERE bk.student_id = ? AND bk.term_id = ? ORDER BY bk.id""")
                .params(studentId, termId).query(Stay.class).list();
    }

    List<Roommate> roommates(long roomId, long termId, long studentId) {
        return jdbc.sql("""
                        SELECT s.full_name, s.student_code, s.cohort, s.major
                        FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id JOIN students s ON s.id = bk.student_id
                        WHERE bs.room_id = ? AND bk.term_id = ? AND bk.student_id <> ? AND bk.status IN ('ASSIGNED', 'CHECKED_IN', 'OVERSTAY')
                        ORDER BY bs.label, bs.id""")
                .params(roomId, termId, studentId).query(Roommate.class).list();
    }
}
