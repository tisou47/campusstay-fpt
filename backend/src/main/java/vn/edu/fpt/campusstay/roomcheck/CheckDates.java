package vn.edu.fpt.campusstay.roomcheck;

import vn.edu.fpt.campusstay.roomcheck.CheckViews.Repeat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

/** When a schedule opens next. Every date is counted from its first one, so nothing drifts. */
final class CheckDates {
    private CheckDates() {}

    record TermDates(LocalDate start, LocalDate end) {
        boolean contains(LocalDate d) {
            return !d.isBefore(start) && !d.isAfter(end);
        }
    }

    /** The first date after {@code after}; empty when there is none, or none yet (TERMLY, no later term). */
    static Optional<LocalDate> next(Repeat repeat, LocalDate first, LocalDate after, Collection<TermDates> terms) {
        return switch (repeat) {
            case ONCE -> Optional.empty();
            case WEEKLY -> firstAfter(after, first::plusWeeks);
            case MONTHLY -> firstAfter(after, first::plusMonths);
            case TERMLY -> terms.stream().filter(t -> t.contains(first)).findFirst().flatMap(own -> {
                long into = ChronoUnit.DAYS.between(own.start(), first);
                return terms.stream().filter(t -> t.start().isAfter(own.start()))
                        .map(t -> t.start().plusDays(into).isAfter(t.end()) ? t.end() : t.start().plusDays(into))
                        .filter(d -> d.isAfter(after)).min(LocalDate::compareTo);
            });
        };
    }

    private static Optional<LocalDate> firstAfter(LocalDate after, IntFunction<LocalDate> nth) {
        return IntStream.iterate(0, k -> k + 1).mapToObj(nth).filter(d -> d.isAfter(after)).findFirst();
    }
}
