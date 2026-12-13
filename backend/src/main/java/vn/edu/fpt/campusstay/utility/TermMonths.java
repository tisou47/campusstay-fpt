package vn.edu.fpt.campusstay.utility;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Lát 24 spec §4.1: readings are monthly and terms do not start on the 1st, so each month belongs to the term holding
 * most of its days (a tie goes to the term that starts first). A month with no term day belongs to none.
 */
final class TermMonths {

    private TermMonths() {}

    /** A term's dates, both ends included. */
    record Span(long id, LocalDate start, LocalDate end) {}

    /** The months of {@code term}, in order; {@code all} holds every term, {@code term} included. */
    static List<YearMonth> of(Span term, List<Span> all) {
        List<YearMonth> out = new ArrayList<>();
        for (YearMonth m = YearMonth.from(term.start()); !m.isAfter(YearMonth.from(term.end())); m = m.plusMonths(1)) {
            if (termOf(m, all).filter(id -> id == term.id()).isPresent()) {
                out.add(m);
            }
        }
        return out;
    }

    static Optional<Long> termOf(YearMonth m, List<Span> all) {
        return all.stream().filter(t -> days(t, m) > 0)
                .max(Comparator.<Span>comparingLong(t -> days(t, m)).thenComparing(Span::start, Comparator.reverseOrder()))
                .map(Span::id);
    }

    private static long days(Span t, YearMonth m) {
        LocalDate from = t.start().isAfter(m.atDay(1)) ? t.start() : m.atDay(1);
        LocalDate to = t.end().isBefore(m.atEndOfMonth()) ? t.end() : m.atEndOfMonth();
        return Math.max(0, ChronoUnit.DAYS.between(from, to) + 1);
    }
}
