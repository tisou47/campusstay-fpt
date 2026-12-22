package vn.edu.fpt.campusstay.inventory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vn.edu.fpt.campusstay.registration.BookingStatuses;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** The single place that decides whether inventory and terms are referenced by registrations, which blocks changes. */
@Component
public class InventoryUsage {

    private final JdbcClient jdbc;
    private final Clock clock;

    public InventoryUsage(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Beds with a booking in any status, or named by a renewal application in any status. */
    public Set<Long> referencedBedIds(Collection<Long> bedIds) {
        if (bedIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql("""
                        SELECT bed_space_id FROM bookings WHERE bed_space_id IN (:ids)
                        UNION
                        SELECT renewal_bed_space_id FROM room_applications WHERE renewal_bed_space_id IN (:ids)""")
                .param("ids", bedIds).query(Long.class).list());
    }

    /**
     * Someone holds a bed of the room in a term that is OPEN or ACTIVE: a booking (ASSIGNED / CHECKED_IN), or a renewal
     * still holding it (it becomes a booking on that very bed at payment).
     */
    public boolean roomOccupied(long roomId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM bookings bk
                            JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                            JOIN academic_terms t ON t.id = bk.term_id
                            WHERE bs.room_id = :room AND bk.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                            )
                              AND t.status IN ('OPEN', 'ACTIVE'))
                        OR EXISTS (SELECT 1 FROM room_applications a
                            JOIN bed_spaces bs ON bs.id = a.renewal_bed_space_id
                            JOIN academic_terms t ON t.id = a.term_id
                            WHERE bs.room_id = :room AND t.status IN ('OPEN', 'ACTIVE')
                              AND (a.status = 'PAID_WAITING_ALLOCATION'
                                   OR a.status = 'PENDING_PAYMENT' AND a.hold_expires_at > :now))""")
                .param("room", roomId).param("now", Timestamp.from(clock.instant())).query(Boolean.class).single();
    }

    public boolean termHasRound2Applications(long termId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM room_applications WHERE term_id = ? AND move_in_on IS NOT NULL)")
                .param(termId).query(Boolean.class).single();
    }

    public boolean termHasApplications(long termId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM room_applications WHERE term_id = ?)")
                .param(termId).query(Boolean.class).single();
    }
}
