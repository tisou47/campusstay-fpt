package vn.edu.fpt.campusstay.payment;

import vn.edu.fpt.campusstay.payment.BankStatement.Line;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Compares a bank statement with the transfers recorded here (spec doi-soat-ngan-hang 4.2). It never guesses: two
 * transfers that look the same are left to a person.
 */
final class StatementMatcher {

    enum Kind { MISSING, NOT_IN_BANK, AMOUNT_DIFFERS }

    /** {@code reference}: the bank's, upper case without spaces, or null. {@code codes}: invoice codes in the content. */
    record Recorded(long id, LocalDate day, String reference, BigDecimal amount, Set<String> codes) {}

    /** {@code line} is null for NOT_IN_BANK, {@code recorded} for MISSING. */
    record Difference(Kind kind, Line line, Recorded recorded) {}

    /** {@code matched}: ids of the recorded transfers found; {@code outside}: statement lines left out because of their day. */
    record Result(List<Long> matched, int outside, List<Difference> differences) {}

    private record Key(BigDecimal amount, String code) {}

    private final LocalDate from;
    private final LocalDate to;
    private final List<Line> lines;
    private final List<Recorded> recorded;
    private final List<Difference> differences = new ArrayList<>();
    private final List<Long> matched = new ArrayList<>();
    private int outside;

    private StatementMatcher(List<Line> lines, List<Recorded> recorded, LocalDate from, LocalDate to) {
        this.lines = new ArrayList<>(lines);
        this.recorded = new ArrayList<>(recorded);
        this.from = from;
        this.to = to;
    }

    /** Pass a day more on each side of the range: a transfer near midnight may carry the next day's date at the bank. */
    static Result match(List<Line> lines, List<Recorded> recorded, LocalDate from, LocalDate to) {
        return new StatementMatcher(lines, recorded, from, to).run();
    }

    private Result run() {
        byReference((l, r) -> l.amount().compareTo(r.amount()) == 0, false);
        byReference((l, r) -> true, true);
        byInvoice();
        for (Line l : lines) {
            if (inRange(l.day())) {
                differences.add(new Difference(Kind.MISSING, l, null));
            } else {
                outside++;
            }
        }
        differences.sort(Comparator.comparingInt(d -> d.line().row()));
        recorded.stream().filter(r -> inRange(r.day())).sorted(Comparator.comparing(Recorded::day).thenComparing(Recorded::id))
                .forEach(r -> differences.add(new Difference(Kind.NOT_IN_BANK, null, r)));
        return new Result(List.copyOf(matched), outside, List.copyOf(differences));
    }

    private void byReference(BiPredicate<Line, Recorded> same, boolean differs) {
        Map<String, List<Recorded>> byReference = new HashMap<>();
        recorded.stream().filter(r -> r.reference() != null)
                .forEach(r -> byReference.computeIfAbsent(r.reference(), k -> new ArrayList<>()).add(r));
        for (Line l : List.copyOf(lines)) {
            byReference.getOrDefault(l.reference(), List.of()).stream()
                    .filter(r -> recorded.contains(r) && same.test(l, r)).findFirst().ifPresent(r -> pair(l, r, differs));
        }
    }

    private void byInvoice() {
        Map<Key, List<Line>> bank = new HashMap<>();
        for (Line l : lines) {
            Set<String> codes = PaymentService.codes(l.content());
            if (codes.size() == 1) {
                bank.computeIfAbsent(new Key(l.amount(), codes.iterator().next()), k -> new ArrayList<>()).add(l);
            }
        }
        Map<Key, List<Recorded>> ours = new HashMap<>();
        for (Recorded r : recorded) {
            if (r.codes().size() == 1) {
                ours.computeIfAbsent(new Key(r.amount(), r.codes().iterator().next()), k -> new ArrayList<>()).add(r);
            }
        }
        bank.forEach((key, group) -> {
            List<Recorded> others = ours.getOrDefault(key, List.of());
            for (Line l : group) {
                List<Recorded> near = others.stream().filter(r -> near(l, r)).toList();
                if (near.size() == 1 && group.stream().filter(o -> near(o, near.getFirst())).count() == 1) {
                    pair(l, near.getFirst(), false);
                }
            }
        });
    }

    private void pair(Line l, Recorded r, boolean differs) {
        lines.remove(l);
        recorded.remove(r);
        if (!inRange(l.day()) && !inRange(r.day())) {
            outside++;
        } else if (differs) {
            differences.add(new Difference(Kind.AMOUNT_DIFFERS, l, r));
        } else {
            matched.add(r.id());
        }
    }

    private static boolean near(Line l, Recorded r) {
        return Math.abs(ChronoUnit.DAYS.between(l.day(), r.day())) <= 1;
    }

    private boolean inRange(LocalDate day) {
        return !day.isBefore(from) && !day.isAfter(to);
    }
}
