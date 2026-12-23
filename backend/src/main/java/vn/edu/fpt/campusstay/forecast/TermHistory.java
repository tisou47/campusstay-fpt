package vn.edu.fpt.campusstay.forecast;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.forecast.PastTerm.Cell;
import vn.edu.fpt.campusstay.forecast.PastTerm.Figures;
import vn.edu.fpt.campusstay.inventory.Season;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What each past term had (plan du-bao-ky-toi, decisions 1, 2, 9, 10, 13, 14). Counts come from check-in dates, never
 * from booking status: once a term closes every booking is CHECKED_OUT.
 */
@Service
public class TermHistory {

    // Usable beds today, as QuotaService counts them, before the room type's own flag is looked at.
    private static final String BEDS_NOW = """
            SELECT r.room_type_id, r.gender, count(*) AS n FROM bed_spaces bs
            JOIN rooms r ON r.id = bs.room_id JOIN buildings b ON b.id = r.building_id
            WHERE bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND b.active GROUP BY r.room_type_id, r.gender""";

    private static final String BEDS_SNAPSHOT = "SELECT room_type_id, gender, beds AS n FROM term_beds WHERE term_id = :term";

    // A student who checked in counts once, in the room of their latest checked-in booking (a room change moves them).
    // A retired room type keeps its row while somebody lived in it.
    private static final String CELLS = """
            WITH beds AS (%s),
            last AS (
                SELECT DISTINCT ON (bk.student_id) r.room_type_id, r.gender,
                       EXISTS (SELECT 1 FROM room_applications a WHERE a.term_id = :term AND a.student_id = bk.student_id
                               AND a.type = 'RENEWAL' AND a.status = 'ALLOCATED') AS renewed
                FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id JOIN rooms r ON r.id = bs.room_id
                WHERE bk.term_id = :term AND bk.check_in_date IS NOT NULL
                ORDER BY bk.student_id, bk.id DESC),
            lived AS (SELECT room_type_id, gender, count(*) AS residents, count(*) FILTER (WHERE renewed) AS renewals
                      FROM last GROUP BY room_type_id, gender)
            SELECT rt.id AS room_type_id, g.gender, coalesce(beds.n, 0) AS beds, coalesce(lived.residents, 0) AS residents,
                   coalesce(lived.renewals, 0) AS renewals
            FROM room_types rt CROSS JOIN (VALUES ('MALE'), ('FEMALE')) AS g (gender)
            LEFT JOIN beds ON beds.room_type_id = rt.id AND beds.gender = g.gender
            LEFT JOIN lived ON lived.room_type_id = rt.id AND lived.gender = g.gender
            WHERE (rt.active AND beds.n > 0) OR lived.residents > 0
            ORDER BY rt.id, g.gender DESC""";

    private record Row(long roomTypeId, Gender gender, int beds, int residents, int renewals) {}

    private record SystemTerm(long id, Season season, int year, String name, String status, boolean snapped) {}

    private record ManualRow(long id, Season season, int year, BigDecimal latePercent, String source) {}

    private final JdbcClient jdbc;
    private final Clock clock;

    public TermHistory(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** First day of a season as the dorm runs them: Spring from January, Summer from May, Fall from September. */
    static LocalDate seasonStart(Season season, int year) {
        return LocalDate.of(year, 1 + 4 * season.ordinal(), 1);
    }

    /**
     * Terms that started before {@code startDate}, oldest first: ACTIVE and CLOSED ones from the system, and the
     * hand-entered ones the system does not have.
     */
    @Transactional(readOnly = true)
    public List<PastTerm> before(LocalDate startDate) {
        List<PastTerm> all = new ArrayList<>();
        for (SystemTerm t : jdbc.sql("""
                        SELECT id, season, year, name, status, EXISTS (SELECT 1 FROM term_beds b WHERE b.term_id = t.id) AS snapped
                        FROM academic_terms t WHERE status IN ('ACTIVE', 'CLOSED') AND start_date < ?""")
                .param(startDate).query(SystemTerm.class).list()) {
            all.add(system(t));
        }
        for (ManualRow m : jdbc.sql("""
                        SELECT id, season, year, late_percent, source FROM past_terms p
                        WHERE NOT EXISTS (SELECT 1 FROM academic_terms t WHERE t.season = p.season AND t.year = p.year)""")
                .query(ManualRow.class).list()) {
            if (seasonStart(m.season(), m.year()).isBefore(startDate)) {
                all.add(manual(m));
            }
        }
        all.sort(Comparator.comparingInt(PastTerm::year).thenComparing(PastTerm::season));
        return all;
    }

    /** Called when the term closes. A term snapshotted once keeps that snapshot. */
    public void snapshotBeds(long termId) {
        jdbc.sql("INSERT INTO term_beds (term_id, room_type_id, gender, beds) SELECT :term, room_type_id, gender, beds FROM ("
                        + CELLS.formatted(BEDS_NOW) + ") c WHERE NOT EXISTS (SELECT 1 FROM term_beds WHERE term_id = :term)")
                .param("term", termId).update();
    }

    private PastTerm system(SystemTerm t) {
        boolean anyApplication = jdbc.sql("SELECT EXISTS (SELECT 1 FROM room_applications WHERE term_id = ?)")
                .param(t.id()).query(Boolean.class).single();
        Map<Cell, Figures> cells = new LinkedHashMap<>();
        for (Row r : jdbc.sql(CELLS.formatted(t.snapped() ? BEDS_SNAPSHOT : BEDS_NOW)).param("term", t.id()).query(Row.class).list()) {
            cells.put(new Cell(r.roomTypeId(), r.gender()), new Figures(r.beds(), r.residents(), anyApplication ? r.renewals() : null));
        }
        // A running term counts today's beds, which are its own; a closed one without a snapshot does not know them.
        boolean bedsKnown = t.snapped() || t.status().equals("ACTIVE");
        return new PastTerm(t.name(), t.season(), t.year(), false, null, bedsKnown, latePercent(t.id()), Map.copyOf(cells));
    }

    /** Utility bills paid late or overdue, of those paid or already due; cancelled ones are left out (decision 13). */
    private Double latePercent(long termId) {
        Map<String, Object> r = jdbc.sql("""
                        SELECT count(*) FILTER (WHERE (status = 'PAID' AND paid_at > due_at)
                                                   OR (status IN ('UNPAID', 'PARTIALLY_PAID') AND due_at < :now)) AS late,
                               count(*) FILTER (WHERE status = 'PAID'
                                                   OR (status IN ('UNPAID', 'PARTIALLY_PAID') AND due_at < :now)) AS base
                        FROM invoices WHERE term_id = :term AND kind = 'UTILITY'""")
                .param("term", termId).param("now", Timestamp.from(clock.instant())).query().singleRow();
        long base = ((Number) r.get("base")).longValue();
        return base == 0 ? null : 100.0 * ((Number) r.get("late")).longValue() / base;
    }

    private PastTerm manual(ManualRow m) {
        Map<Cell, Figures> cells = new LinkedHashMap<>();
        jdbc.sql("SELECT room_type_id, gender, beds, residents, renewals FROM past_term_rooms WHERE past_term_id = ?")
                .param(m.id()).query(rs -> {
                    Integer renewals = (Integer) rs.getObject("renewals");
                    cells.put(new Cell(rs.getLong("room_type_id"), Gender.valueOf(rs.getString("gender"))),
                            new Figures(rs.getInt("beds"), rs.getInt("residents"), renewals));
                });
        return new PastTerm(m.season().displayName(m.year()), m.season(), m.year(), true, m.source(), true,
                m.latePercent() == null ? null : m.latePercent().doubleValue(), Map.copyOf(cells));
    }
}
