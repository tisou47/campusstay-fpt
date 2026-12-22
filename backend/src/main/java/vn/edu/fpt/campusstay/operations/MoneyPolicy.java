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
public final class MoneyPolicy {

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

    /** The room fee of a stay that may move in from {@code moveInOn} (round 2, BR-DK-11); null or the start: the term price. */
    public static BigDecimal priceFrom(BigDecimal termPrice, LocalDate start, LocalDate end, LocalDate moveInOn) {
        return moveInOn == null || !moveInOn.isAfter(start) ? termPrice
                : prorata(termPrice, remaining(start, end, moveInOn), total(start, end), 100);
    }

    /** (newPrice − oldPrice) × remaining / total: positive = the student owes, negative = refund. */
    static BigDecimal roomDiff(BigDecimal oldPrice, BigDecimal newPrice, long remaining, long total) {
        BigDecimal diff = newPrice.subtract(oldPrice);
        return diff.signum() < 0 ? prorata(diff.negate(), remaining, total, 100).negate() : prorata(diff, remaining, total, 100);
    }

    /** Slice 14 plan ruling 12: the business day the grace ends, 00:00 of (term end + 1) plus {@code graceHours}. */
    static LocalDate graceDay(LocalDate termEnd, int graceHours) {
        return termEnd.plusDays(1).atStartOfDay().plusHours(graceHours).toLocalDate();
    }

    /** Slice 14 spec 5.3: days from the grace day (counted) to the day the student left (not counted). */
    static long overstayDays(LocalDate graceDay, LocalDate leaveDate) {
        return Math.max(0, ChronoUnit.DAYS.between(graceDay, leaveDate));
    }

    /** Slice 14 spec 5.3: (price ÷ term days, down to the thousand) × days × rate, down to the thousand. */
    static BigDecimal overstay(BigDecimal price, long termDays, long days, BigDecimal rate) {
        if (termDays == 0 || days == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal perDay = thousands(price.divide(BigDecimal.valueOf(termDays), 2, RoundingMode.DOWN));
        return thousands(perDay.multiply(BigDecimal.valueOf(days)).multiply(rate));
    }

    private static BigDecimal thousands(BigDecimal v) {
        return v.divide(THOUSAND, 0, RoundingMode.DOWN).multiply(THOUSAND);
    }
}
