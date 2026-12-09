package vn.edu.fpt.campusstay.operations;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.DailyJob;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Spec slice 7 §5: a student renewed onto the same bed never leaves the room. From the new term's start date the old
 * booking is CHECKED_OUT on the old end date and the new one CHECKED_IN on the new start date: no record, no
 * settlement. Only rows still in their source state change, so a day runs again harmlessly (plan ruling 9).
 */
@Component
class RolloverJob implements DailyJob {

    private final JdbcClient jdbc;

    RolloverJob(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String name() {
        return "TERM_ROLLOVER";
    }

    @Override
    public List<String> run(LocalDate day) {
        record Pair(long newId, long oldId, String termName) {}
        List<Pair> pairs = jdbc.sql("""
                        SELECT nb.id AS new_id, ob.id AS old_id, nt.name AS term_name
                        FROM bookings nb JOIN academic_terms nt ON nt.id = nb.term_id
                        JOIN bookings ob ON ob.id = nb.previous_booking_id
                        WHERE nb.status = 'ASSIGNED' AND ob.status = 'CHECKED_IN' AND ob.bed_space_id = nb.bed_space_id
                          AND nt.status IN ('OPEN', 'ACTIVE') AND nt.start_date <= ?
                        ORDER BY nb.id FOR UPDATE OF nb, ob""")
                .param(day).query(Pair.class).list();
        for (Pair p : pairs) {
            jdbc.sql("""
                            UPDATE bookings SET status = 'CHECKED_OUT',
                                check_out_date = (SELECT end_date FROM academic_terms WHERE id = bookings.term_id)
                            WHERE id = ?""").param(p.oldId()).update();
            jdbc.sql("""
                            UPDATE bookings SET status = 'CHECKED_IN',
                                check_in_date = (SELECT start_date FROM academic_terms WHERE id = bookings.term_id)
                            WHERE id = ?""").param(p.newId()).update();
        }
        List<String> out = new ArrayList<>();
        pairs.stream().map(Pair::termName).distinct().forEach(term -> out.add("Kỳ " + term + ": "
                + pairs.stream().filter(p -> p.termName().equals(term)).count()
                + " sinh viên ở lại đúng giường cũ được chuyển kỳ tự động"));
        return out;
    }
}
