package vn.edu.fpt.campusstay.utility;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The utility split of spec slice 8 §4 (design §9.2), without a database. A night d of the month counts for a stay when
 * check_in ≤ d &lt; check_out, so a transfer day belongs to the new room only. Money is whole đồng.
 */
public final class UtilitySplit {

    private UtilitySplit() {}

    record Stay(long bookingId, long studentId, long nights) {}

    /** One room's month: usage (curr − prev), per-bed quotas of its room type, D days, flat prices, its stays. */
    record Room(BigDecimal elecUsed, BigDecimal waterUsed, BigDecimal elecQuotaPerBed, BigDecimal waterQuotaPerBed,
                int days, BigDecimal elecPrice, BigDecimal waterPrice, List<Stay> stays) {}

    record Share(long bookingId, long studentId, long nights, long amount) {}

    /** Quotas and excesses rounded to 2 decimals for display; the amounts are computed from the exact values. */
    record Result(long totalNights, BigDecimal elecQuota, BigDecimal waterQuota, BigDecimal elecExcess,
                  BigDecimal waterExcess, long elecAmount, long waterAmount, long total, List<Share> shares) {}

    /** Nights of a stay inside the month; a null check-in counts nothing, a null check-out runs to the month's end. */
    static long nights(LocalDate checkIn, LocalDate checkOut, YearMonth month) {
        if (checkIn == null) {
            return 0;
        }
        LocalDate from = max(checkIn, month.atDay(1));
        LocalDate to = checkOut == null ? month.plusMonths(1).atDay(1) : min(checkOut, month.plusMonths(1).atDay(1));
        return Math.max(0, ChronoUnit.DAYS.between(from, to));
    }

    static Result split(Room room) {
        long sumNights = room.stays().stream().mapToLong(Stay::nights).sum();
        BigDecimal d = BigDecimal.valueOf(room.days());
        BigDecimal n = BigDecimal.valueOf(sumNights);
        // E × price = (used × D − quota × Σd) × price / D: one rounding, at the end.
        BigDecimal elecOver = room.elecUsed().multiply(d).subtract(room.elecQuotaPerBed().multiply(n)).max(BigDecimal.ZERO);
        BigDecimal waterOver = room.waterUsed().multiply(d).subtract(room.waterQuotaPerBed().multiply(n)).max(BigDecimal.ZERO);
        long elecAmount = elecOver.multiply(room.elecPrice()).divide(d, 0, RoundingMode.HALF_UP).longValueExact();
        long waterAmount = waterOver.multiply(room.waterPrice()).divide(d, 0, RoundingMode.HALF_UP).longValueExact();
        long total = elecAmount + waterAmount;
        List<Share> shares = new ArrayList<>();
        if (sumNights > 0) {
            long[] weights = room.stays().stream().mapToLong(Stay::nights).toArray();
            long[] ids = room.stays().stream().mapToLong(Stay::bookingId).toArray();
            long[] amounts = largestRemainder(total, weights, ids);
            for (int i = 0; i < amounts.length; i++) {
                Stay s = room.stays().get(i);
                shares.add(new Share(s.bookingId(), s.studentId(), s.nights(), amounts[i]));
            }
        }
        return new Result(sumNights, room.elecQuotaPerBed().multiply(n).divide(d, 2, RoundingMode.HALF_UP),
                room.waterQuotaPerBed().multiply(n).divide(d, 2, RoundingMode.HALF_UP),
                elecOver.divide(d, 2, RoundingMode.HALF_UP), waterOver.divide(d, 2, RoundingMode.HALF_UP),
                elecAmount, waterAmount, total, shares);
    }

    /**
     * total × w_i / Σw by largest remainder: whole parts first, then 1 đồng each to the largest remainders (tie: the
     * smaller id first). Σw must be positive.
     */
    public static long[] largestRemainder(long total, long[] weights, long[] ids) {
        long sum = 0;
        for (long w : weights) {
            sum += w;
        }
        long[] out = new long[weights.length];
        long[] rem = new long[weights.length];
        long given = 0;
        for (int i = 0; i < weights.length; i++) {
            long product = Math.multiplyExact(total, weights[i]);
            out[i] = product / sum;
            rem[i] = product % sum;
            given += out[i];
        }
        long left = total - given;
        Integer[] order = IntStream.range(0, weights.length).boxed().toArray(Integer[]::new);
        java.util.Arrays.sort(order, Comparator.<Integer>comparingLong(i -> -rem[i]).thenComparingLong(i -> ids[i]));
        for (int k = 0; k < left; k++) {
            out[order[k]]++;
        }
        return out;
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }
}
