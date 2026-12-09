package vn.edu.fpt.campusstay.operations;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Money rules of spec slice 7 §7. Days are counted between dates: a term lasts end − start days and a student leaving
 * on day d leaves end − d of them, clamped to the term (no-show and leaving before the start: the whole term).
 * Every amount rounds toward zero to the thousand.
 */
final class MoneyPolicy {

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

    private MoneyPolicy() {}

    static long total(LocalDate start, LocalDate end) {
        return Math.max(0, ChronoUnit.DAYS.between(start, end));
    }

    static long remaining(LocalDate start, LocalDate end, LocalDate leave) {
        return Math.clamp(ChronoUnit.DAYS.between(leave, end), 0, total(start, end));
    }

    /** amount × remaining / total × percent%, rounded down to the thousand; 0 for an empty term. */
    static BigDecimal prorata(BigDecimal amount, long remaining, long total, int percent) {
        if (total == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal raw = amount.multiply(BigDecimal.valueOf(remaining * percent))
                .divide(BigDecimal.valueOf(total * 100L), 2, RoundingMode.DOWN);
        return thousands(raw);
    }

    /** (newPrice − oldPrice) × remaining / total: positive = the student owes, negative = refund. */
    static BigDecimal roomDiff(BigDecimal oldPrice, BigDecimal newPrice, long remaining, long total) {
        BigDecimal diff = newPrice.subtract(oldPrice);
        return diff.signum() < 0 ? prorata(diff.negate(), remaining, total, 100).negate() : prorata(diff, remaining, total, 100);
    }

    private static BigDecimal thousands(BigDecimal v) {
        return v.divide(THOUSAND, 0, RoundingMode.DOWN).multiply(THOUSAND);
    }
}
