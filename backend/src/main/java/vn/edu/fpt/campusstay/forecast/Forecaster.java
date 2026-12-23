package vn.edu.fpt.campusstay.forecast;

import vn.edu.fpt.campusstay.forecast.ForecastView.Check;
import vn.edu.fpt.campusstay.forecast.ForecastView.Phase;
import vn.edu.fpt.campusstay.forecast.ForecastView.Rule;
import vn.edu.fpt.campusstay.forecast.ForecastView.RuleKind;
import vn.edu.fpt.campusstay.forecast.PastTerm.Cell;
import vn.edu.fpt.campusstay.forecast.PastTerm.Figures;
import vn.edu.fpt.campusstay.inventory.Season;
import vn.edu.fpt.campusstay.inventory.TermOrder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * The forecast formula (spec du-bao-ky-toi 5.2, plan decisions 3–8, 11, 12). Pure: no Spring, no database, no clock.
 * Unknown (null) stays unknown at every step, it is never taken as 0.
 */
public final class Forecaster {

    /** Paid applications of the forecast term per cell, by round. */
    public record Paid(Phase renewalPhase, Phase newPhase, Map<Cell, Integer> renewals, Map<Cell, Integer> fresh) {}

    /** {@code residents}: capped at the beds; {@code shortBy}: what did not fit. */
    public record CellResult(Cell cell, int beds, int residents, int shortBy, int paid) {}

    /** {@code renewalRate}: a fraction, null when unknown. {@code rate}: percent, null without beds. */
    public record Result(List<CellResult> cells, int residents, int beds, Double rate, Double renewalRate, Integer renewals,
                         Integer fresh, Double latePercent, Rule renewalRule, Rule freshRule) {}

    /** One term's value in a series; null: unknown. */
    record Point(String name, Season season, int year, Double value) {}

    record Estimate(double value, Rule rule) {}

    private static final Paid NOTHING_PAID = new Paid(Phase.BEFORE, Phase.BEFORE, Map.of(), Map.of());

    private Forecaster() {}

    /**
     * Rule Q (decision 4): with at least 3 known values and one for the same season a year before, that value;
     * otherwise the average of the last 3 known values; none known, null.
     */
    static Estimate q(Season season, int year, List<Point> series) {
        List<Point> known = series.stream().filter(p -> p.value() != null).toList();
        if (known.isEmpty()) {
            return null;
        }
        if (known.size() >= 3) {
            for (Point p : known) {
                if (p.season() == season && p.year() == year - 1) {
                    return new Estimate(p.value(), new Rule(RuleKind.SAME_SEASON, List.of(p.name())));
                }
            }
        }
        List<Point> last = known.subList(Math.max(0, known.size() - 3), known.size());
        return new Estimate(last.stream().mapToDouble(Point::value).average().orElseThrow(),
                new Rule(RuleKind.AVERAGE, last.stream().map(Point::name).toList()));
    }

    /** {@code history}: oldest first, every term before the forecast one. Null when there is no history. */
    public static Result forecast(Season season, int year, List<PastTerm> history, Map<Cell, Integer> beds, Paid paid) {
        if (history.isEmpty()) {
            return null;
        }
        Estimate rate = q(season, year, series(history, t -> renewalRate(history, t)));
        Estimate fresh = q(season, year, series(history, Forecaster::fresh));
        Double late = value(q(season, year, series(history, PastTerm::latePercent)));
        PastTerm current = find(history, TermOrder.previous(season, year));

        // A fixed order, so rounding ties always go the same way.
        Set<Cell> cells = new TreeSet<>(Comparator.comparingLong(Cell::roomTypeId).thenComparing(Cell::gender));
        cells.addAll(beds.keySet());
        lastTerms(history, 3).forEach(t -> cells.addAll(t.cells().keySet()));
        cells.addAll(paid.renewals().keySet());
        cells.addAll(paid.fresh().keySet());
        Map<Cell, Double> demand = new LinkedHashMap<>();
        Integer renewals = null;
        Rule renewalRule;
        Rule freshRule;
        if (rate == null || fresh == null || current == null) {
            // Decision 5: no rate or no new-student count, so the total of past terms stands in, split as they lived.
            Estimate total = q(season, year, series(history, t -> (double) residents(t)));
            Map<Cell, Double> split = split(total.value(), cells, weights(lastTerms(history, 3), f -> f.residents()), beds);
            boolean exact = paid.renewalPhase() == Phase.CLOSED && paid.newPhase() == Phase.CLOSED;
            for (Cell c : cells) {
                demand.put(c, withPaid(split.get(c), get(paid.renewals(), c) + get(paid.fresh(), c), exact));
            }
            renewalRule = freshRule = new Rule(RuleKind.TOTAL_ONLY, total.rule().terms());
        } else {
            // Decision 6: renewals as people live now, new students as they came in the last terms.
            Map<Cell, Double> ren = split(residents(current) * rate.value(), cells, weights(List.of(current), f -> f.residents()), beds);
            List<PastTerm> withFresh = history.stream().filter(t -> fresh(t) != null).toList();
            Map<Cell, Double> freshWeights = weights(lastTerms(withFresh, 3),
                    f -> f.residents() - (f.renewals() == null ? 0 : f.renewals()));
            if (sum(freshWeights) == 0) {
                freshWeights = weights(lastTerms(history, 3), f -> f.residents());
            }
            Map<Cell, Double> fr = split(fresh.value(), cells, freshWeights, beds);
            double renewalTotal = 0;
            for (Cell c : cells) {
                double r = withPaid(ren.get(c), get(paid.renewals(), c), paid.renewalPhase() == Phase.CLOSED);
                renewalTotal += r;
                demand.put(c, r + withPaid(fr.get(c), get(paid.fresh(), c), paid.newPhase() == Phase.CLOSED));
            }
            renewals = (int) Math.round(renewalTotal);
            renewalRule = rate.rule();
            freshRule = fresh.rule();
        }

        Map<Cell, Integer> wanted = roundToTotal(demand);
        List<CellResult> results = new ArrayList<>();
        int residents = 0;
        for (Cell c : cells) {
            int b = beds.getOrDefault(c, 0);
            int w = wanted.get(c);
            int p = get(paid.renewals(), c) + get(paid.fresh(), c);
            if (b == 0 && w == 0 && p == 0) {
                continue;
            }
            int in = Math.min(w, b);
            residents += in;
            results.add(new CellResult(c, b, in, w - in, p));
        }
        int totalBeds = beds.values().stream().mapToInt(Integer::intValue).sum();
        int total = wanted.values().stream().mapToInt(Integer::intValue).sum();
        return new Result(List.copyOf(results), residents, totalBeds, totalBeds == 0 ? null : 100.0 * residents / totalBeds,
                value(rate), renewals, renewals == null ? null : total - renewals, late, renewalRule, freshRule);
    }

    /**
     * Each past term with at least one term before it, forecast from those earlier terms only (no paid applications)
     * on its own beds, against what it had (decision 11). Terms without beds are skipped.
     */
    public static List<Check> check(List<PastTerm> history) {
        List<Check> checks = new ArrayList<>();
        for (int i = 1; i < history.size(); i++) {
            PastTerm t = history.get(i);
            Map<Cell, Integer> beds = new LinkedHashMap<>();
            t.cells().forEach((c, f) -> beds.put(c, f.beds()));
            Double actual = rate(t);
            Result r = forecast(t.season(), t.year(), List.copyOf(history.subList(0, i)), beds, NOTHING_PAID);
            if (actual != null && r != null && r.rate() != null) {
                checks.add(new Check(t.name(), r.rate(), actual, r.rate() - actual));
            }
        }
        return checks;
    }

    // ---- one term ----

    static int residents(PastTerm t) {
        return t.cells().values().stream().mapToInt(Figures::residents).sum();
    }

    static int beds(PastTerm t) {
        return t.cells().values().stream().mapToInt(Figures::beds).sum();
    }

    /** Unknown when a cell where people lived has no renewal count. */
    static Integer renewals(PastTerm t) {
        int sum = 0;
        for (Figures f : t.cells().values()) {
            if (f.renewals() == null) {
                if (f.residents() > 0) {
                    return null;
                }
            } else {
                sum += f.renewals();
            }
        }
        return sum;
    }

    /** Percent, at most 100; null without beds (decision 12). */
    static Double rate(PastTerm t) {
        int b = beds(t);
        return b == 0 ? null : Math.min(100.0, 100.0 * residents(t) / b);
    }

    /** Renewals of the term ÷ residents of the term right before it (decision 3); a fraction. */
    static Double renewalRate(List<PastTerm> history, PastTerm t) {
        Integer renewed = renewals(t);
        PastTerm before = find(history, TermOrder.previous(t.season(), t.year()));
        return renewed == null || before == null || residents(before) == 0 ? null : (double) renewed / residents(before);
    }

    private static Double fresh(PastTerm t) {
        Integer renewed = renewals(t);
        return renewed == null ? null : (double) (residents(t) - renewed);
    }

    // ---- helpers ----

    private static List<Point> series(List<PastTerm> history, Function<PastTerm, Double> value) {
        return history.stream().map(t -> new Point(t.name(), t.season(), t.year(), value.apply(t))).toList();
    }

    private static Double value(Estimate e) {
        return e == null ? null : e.value();
    }

    private static PastTerm find(List<PastTerm> history, TermOrder.Key key) {
        return history.stream().filter(t -> t.season() == key.season() && t.year() == key.year()).findFirst().orElse(null);
    }

    private static List<PastTerm> lastTerms(List<PastTerm> terms, int n) {
        return terms.subList(Math.max(0, terms.size() - n), terms.size());
    }

    private static Map<Cell, Double> weights(List<PastTerm> terms, ToDoubleFunction<Figures> weight) {
        Map<Cell, Double> w = new LinkedHashMap<>();
        terms.forEach(t -> t.cells().forEach((c, f) -> w.merge(c, weight.applyAsDouble(f), Double::sum)));
        return w;
    }

    private static double sum(Map<Cell, Double> m) {
        return m.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    /**
     * {@code total} over {@code cells} by {@code weights}; by beds when the weights are all 0. A weight outside
     * {@code cells} (a room type only found in older terms) is dropped, so nobody is lost to it.
     */
    private static Map<Cell, Double> split(double total, Set<Cell> cells, Map<Cell, Double> weights, Map<Cell, Integer> beds) {
        Map<Cell, Double> w = new LinkedHashMap<>(weights);
        w.keySet().retainAll(cells);
        if (sum(w) == 0) {
            beds.forEach((c, b) -> w.put(c, (double) b));
        }
        double all = sum(w);
        Map<Cell, Double> out = new LinkedHashMap<>();
        for (Cell c : cells) {
            out.put(c, all == 0 ? 0 : total * w.getOrDefault(c, 0.0) / all);
        }
        return out;
    }

    /** Decision 7: never below what is paid; once the round closed, exactly what is paid. */
    private static double withPaid(double forecast, int paid, boolean closed) {
        return closed ? paid : Math.max(forecast, paid);
    }

    private static int get(Map<Cell, Integer> m, Cell c) {
        return m.getOrDefault(c, 0);
    }

    /** Decision 8: whole numbers by largest remainder, adding up to the rounded total. */
    private static Map<Cell, Integer> roundToTotal(Map<Cell, Double> values) {
        long total = Math.round(values.values().stream().mapToDouble(Double::doubleValue).sum());
        Map<Cell, Integer> out = new LinkedHashMap<>();
        values.forEach((c, v) -> out.put(c, (int) Math.floor(v)));
        long left = total - out.values().stream().mapToInt(Integer::intValue).sum();
        List<Cell> byRemainder = new ArrayList<>(values.keySet());
        byRemainder.sort(Comparator.comparingDouble((Cell c) -> values.get(c) - Math.floor(values.get(c))).reversed());
        for (int i = 0; i < left; i++) {
            out.merge(byRemainder.get(i), 1, Integer::sum);
        }
        return out;
    }
}
