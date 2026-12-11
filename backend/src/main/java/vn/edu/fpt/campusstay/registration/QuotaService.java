package vn.edu.fpt.campusstay.registration;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;

/**
 * Live quota per (term, room type, gender), never stored (design 6.3). The only source for both the manager's table
 * and the "N slots left" a student sees.
 */
@Service
public class QuotaService {

    public record QuotaRow(long roomTypeId, String roomTypeCode, String roomTypeName, Gender gender, long capacity,
                           long booked, long holding, long paidWaiting, long remaining) {}

    // capacity: ACTIVE beds of ACTIVE rooms in active buildings. booked: ASSIGNED/CHECKED_IN bookings on those beds.
    // holding: PENDING_PAYMENT still inside its hold (lazy expiry). A paid renewal is ALLOCATED and counted once, as a booking.
    private static final String ROWS = """
            WITH beds AS (
                SELECT bs.id, r.room_type_id, r.gender FROM bed_spaces bs
                JOIN rooms r ON r.id = bs.room_id
                JOIN buildings b ON b.id = r.building_id
                WHERE bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND b.active),
            cap AS (SELECT room_type_id, gender, count(*) AS n FROM beds GROUP BY room_type_id, gender),
            booked AS (
                SELECT beds.room_type_id, beds.gender, count(*) AS n FROM bookings bk JOIN beds ON beds.id = bk.bed_space_id
                WHERE bk.term_id = :term AND bk.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                )
                GROUP BY beds.room_type_id, beds.gender),
            apps AS (
                SELECT room_type_id, gender,
                       count(*) FILTER (WHERE status = 'PENDING_PAYMENT' AND hold_expires_at > :now) AS holding,
                       count(*) FILTER (WHERE status = 'PAID_WAITING_ALLOCATION') AS paid
                FROM room_applications WHERE term_id = :term GROUP BY room_type_id, gender)
            SELECT rt.id AS room_type_id, rt.code AS room_type_code, rt.name AS room_type_name, g.gender,
                   coalesce(cap.n, 0) AS capacity, coalesce(booked.n, 0) AS booked,
                   coalesce(apps.holding, 0) AS holding, coalesce(apps.paid, 0) AS paid_waiting,
                   greatest(0, coalesce(cap.n, 0) - coalesce(booked.n, 0) - coalesce(apps.holding, 0) - coalesce(apps.paid, 0)) AS remaining
            FROM room_types rt
            CROSS JOIN (VALUES ('MALE'), ('FEMALE')) AS g (gender)
            LEFT JOIN cap ON cap.room_type_id = rt.id AND cap.gender = g.gender
            LEFT JOIN booked ON booked.room_type_id = rt.id AND booked.gender = g.gender
            LEFT JOIN apps ON apps.room_type_id = rt.id AND apps.gender = g.gender
            WHERE rt.active
            ORDER BY rt.code, g.gender DESC""";

    private final JdbcClient jdbc;
    private final Clock clock;

    public QuotaService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Active room types × both genders. */
    @Transactional(readOnly = true)
    public List<QuotaRow> rows(long termId) {
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM academic_terms WHERE id = ?)").param(termId).query(Boolean.class).single()) {
            throw BusinessException.notFound();
        }
        return jdbc.sql(ROWS).param("term", termId).param("now", Timestamp.from(clock.instant()))
                .query(QuotaRow.class).list();
    }

    public long remaining(long termId, long roomTypeId, Gender gender) {
        return rows(termId).stream().filter(r -> r.roomTypeId() == roomTypeId && r.gender() == gender)
                .mapToLong(QuotaRow::remaining).findFirst().orElse(0);
    }

    /**
     * Serializes every writer of one quota bucket until the transaction ends. Two-int form with a non-hashed key, so
     * different buckets never collide (design 6.3).
     */
    public void lock(long termId, long roomTypeId, Gender gender) {
        jdbc.sql("SELECT 1 FROM (SELECT pg_advisory_xact_lock(?, ?)) AS l")
                .params(Math.toIntExact(termId), Math.toIntExact(roomTypeId * 2 + gender.ordinal()))
                .query(Integer.class).single();
    }
}
