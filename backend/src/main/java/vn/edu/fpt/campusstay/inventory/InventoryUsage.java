package vn.edu.fpt.campusstay.inventory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** The single place that decides whether inventory and terms are referenced by registrations, which blocks changes. */
@Component
public class InventoryUsage {

    private final JdbcClient jdbc;

    public InventoryUsage(JdbcClient jdbc) {
        this.jdbc = jdbc;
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

    /** Someone holds a bed of the room (ASSIGNED / CHECKED_IN) in a term that is OPEN or ACTIVE. */
    public boolean roomOccupied(long roomId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM bookings bk
                            JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                            JOIN academic_terms t ON t.id = bk.term_id
                            WHERE bs.room_id = ? AND bk.status IN ('ASSIGNED', 'CHECKED_IN')
                              AND t.status IN ('OPEN', 'ACTIVE'))""")
                .param(roomId).query(Boolean.class).single();
    }

    public boolean termHasApplications(long termId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM room_applications WHERE term_id = ?)")
                .param(termId).query(Boolean.class).single();
    }
}
