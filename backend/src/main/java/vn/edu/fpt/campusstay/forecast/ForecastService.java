package vn.edu.fpt.campusstay.forecast;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.forecast.ForecastView.Check;
import vn.edu.fpt.campusstay.forecast.ForecastView.Confidence;
import vn.edu.fpt.campusstay.forecast.ForecastView.History;
import vn.edu.fpt.campusstay.forecast.ForecastView.Phase;
import vn.edu.fpt.campusstay.forecast.ForecastView.Room;
import vn.edu.fpt.campusstay.forecast.ForecastView.RuleKind;
import vn.edu.fpt.campusstay.forecast.ForecastView.Term;
import vn.edu.fpt.campusstay.forecast.PastTerm.Cell;
import vn.edu.fpt.campusstay.inventory.Season;
import vn.edu.fpt.campusstay.registration.QuotaService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Puts history, the upcoming term and its paid applications through {@link Forecaster}. Recomputed each time, never stored. */
@Service
public class ForecastService {

    private record Upcoming(long id, String name, Season season, int year, LocalDate startDate, Instant renewalOpenAt,
                            Instant renewalCloseAt, Instant registrationOpenAt, Instant registrationCloseAt) {}

    private record PaidRow(long roomTypeId, Gender gender, String type, int n) {}

    private static final LocalDate NO_END = LocalDate.of(9999, 12, 31);

    private final TermHistory termHistory;
    private final QuotaService quota;
    private final JdbcClient jdbc;
    private final Clock clock;

    public ForecastService(TermHistory termHistory, QuotaService quota, JdbcClient jdbc, Clock clock) {
        this.termHistory = termHistory;
        this.quota = quota;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ForecastView view() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, ClockConfig.ZONE);
        // The nearest term that has not started yet (spec 5.2).
        Upcoming next = jdbc.sql("""
                        SELECT id, name, season, year, start_date, renewal_open_at, renewal_close_at, registration_open_at,
                               registration_close_at
                        FROM academic_terms WHERE status IN ('DRAFT', 'OPEN') AND start_date > ? ORDER BY start_date LIMIT 1""")
                .param(today).query(Upcoming.class).optional().orElse(null);
        List<PastTerm> history = termHistory.before(next == null ? NO_END : next.startDate());
        List<Check> raw = Forecaster.check(history);
        List<Check> checks = raw.stream()
                .map(c -> new Check(c.term(), r1(c.predicted()), r1(c.actual()), r1(c.diff()))).toList();
        Double averageError = raw.isEmpty() ? null : raw.stream().mapToDouble(c -> Math.abs(c.diff())).average().orElseThrow();
        List<History> rows = history.stream().map(t -> new History(t.name(), t.manual(), t.source(), t.bedsKnown(),
                Forecaster.beds(t), Forecaster.residents(t), Forecaster.renewals(t), r1(Forecaster.rate(t)),
                percent(Forecaster.renewalRate(history, t)), r1(t.latePercent()))).toList();
        if (next == null) {
            return new ForecastView(null, history.size(), null, null, null, null, null, null, null, null, null, null, null,
                    List.of(), null, null, null, null, List.of(), rows, checks, r1(averageError));
        }

        Phase renewalPhase = phase(next.renewalOpenAt(), next.renewalCloseAt(), now);
        Phase newPhase = phase(next.registrationOpenAt(), next.registrationCloseAt(), now);
        Map<Cell, Integer> beds = new HashMap<>();
        quota.rows(next.id()).stream().filter(q -> q.capacity() > 0)
                .forEach(q -> beds.put(new Cell(q.roomTypeId(), q.gender()), (int) q.capacity()));
        Map<Cell, Integer> paidRenewals = new HashMap<>();
        Map<Cell, Integer> paidFresh = new HashMap<>();
        // Paid means paid: a hold not yet paid is not counted (decision 7).
        jdbc.sql("""
                        SELECT room_type_id, gender, type, count(*) AS n FROM room_applications
                        WHERE term_id = ? AND status IN ('PAID_WAITING_ALLOCATION', 'ALLOCATED') GROUP BY room_type_id, gender, type""")
                .param(next.id()).query(PaidRow.class).list()
                .forEach(p -> (p.type().equals("RENEWAL") ? paidRenewals : paidFresh).put(new Cell(p.roomTypeId(), p.gender()), p.n()));

        Forecaster.Result r = Forecaster.forecast(next.season(), next.year(), history, beds,
                new Forecaster.Paid(renewalPhase, newPhase, paidRenewals, paidFresh));
        Term term = new Term(next.id(), next.name(), next.startDate());
        if (r == null) {
            return new ForecastView(term, 0, null, null, null, null, null, null, null, null, null, null, null, List.of(),
                    renewalPhase, newPhase, null, null, List.of(), rows, checks, r1(averageError));
        }

        Map<Long, String> names = new HashMap<>();
        jdbc.sql("SELECT id, name FROM room_types").query(rs -> {
            names.put(rs.getLong("id"), rs.getString("name"));
        });
        Map<Long, BigDecimal> prices = new HashMap<>();
        jdbc.sql("SELECT room_type_id, price FROM term_room_prices WHERE term_id = ?").param(next.id())
                .query(rs -> {
                    prices.put(rs.getLong("room_type_id"), rs.getBigDecimal("price"));
                });
        List<Room> rooms = new ArrayList<>();
        BigDecimal fee = BigDecimal.ZERO;
        TreeSet<String> missing = new TreeSet<>();
        for (Forecaster.CellResult c : r.cells()) {
            long type = c.cell().roomTypeId();
            BigDecimal price = prices.get(type);
            if (price != null) {
                fee = fee.add(price.multiply(BigDecimal.valueOf(c.residents())));
            } else if (c.residents() > 0) {
                missing.add(names.get(type));
            }
            rooms.add(new Room(type, names.get(type), c.cell().gender(), c.beds(), c.residents(), c.shortBy(), c.paid(), price));
        }
        rooms.sort(Comparator.comparingLong(Room::roomTypeId).thenComparing(Room::gender));
        Double rate = r1(r.rate());
        boolean ranged = checks.size() >= 3 && r.rate() != null;
        Confidence confidence = r.renewalRule().kind() == RuleKind.SAME_SEASON && r.freshRule().kind() == RuleKind.SAME_SEASON
                ? Confidence.MEDIUM : Confidence.LOW;
        return new ForecastView(term, history.size(), confidence, r.residents(), r.beds(), rate,
                ranged ? r1(Math.max(0, r.rate() - averageError)) : null,
                ranged ? r1(Math.min(100, r.rate() + averageError)) : null,
                percent(r.renewalRate()), r.renewals(), r.fresh(), r1(r.latePercent()), fee, List.copyOf(missing),
                renewalPhase, newPhase, r.renewalRule(), r.freshRule(), rooms, rows, checks, r1(averageError));
    }

    /** A milestone not set yet counts as not open (decision 7). */
    private static Phase phase(Instant openAt, Instant closeAt, Instant now) {
        if (openAt == null || now.isBefore(openAt)) {
            return Phase.BEFORE;
        }
        return closeAt == null || now.isBefore(closeAt) ? Phase.OPEN : Phase.CLOSED;
    }

    private static Double r1(Double v) {
        return v == null ? null : Math.round(v * 10) / 10.0;
    }

    private static Double percent(Double fraction) {
        return fraction == null ? null : r1(fraction * 100);
    }
}
