package vn.edu.fpt.campusstay.utility;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * The utility split of lát 24 spec §4.2–4.3, without a database. A night d counts for a stay when
 * check_in ≤ d &lt; check_out, so a transfer day belongs to the new room only. Money is whole đồng.
 */
public final class UtilitySplit {

    private UtilitySplit() {}

    /** {@code UTILITY_SPLIT_MODE}: by nights stayed, or one equal part per student with a night. */
    public enum Mode { NIGHTS, EQUAL }

    record Stay(long bookingId, long studentId, long nights) {}

    /** One room's term: usage, the room's quota for the whole term, flat prices, its stays. */
    record Room(BigDecimal elecUsed, BigDecimal waterUsed, BigDecimal elecQuota, BigDecimal waterQuota,
                BigDecimal elecPrice, BigDecimal waterPrice, List<Stay> stays) {}

    record Share(long bookingId, long studentId, long nights, long amount) {}

    record Result(long totalNights, BigDecimal elecExcess, BigDecimal waterExcess, long elecAmount, long waterAmount,
                  long total, List<Share> shares) {}

    /** Nights of a stay inside the month; a null check-in counts nothing, a null check-out runs to the month's end. */
    static long nights(LocalDate checkIn, LocalDate checkOut, YearMonth month) {
        if (checkIn == null) {
            return 0;
        }
        LocalDate from = max(checkIn, month.atDay(1));
        LocalDate to = checkOut == null ? month.plusMonths(1).atDay(1) : min(checkOut, month.plusMonths(1).atDay(1));
        return Math.max(0, ChronoUnit.DAYS.between(from, to));
    }

    /** Electricity and water apart (BR-DN-03): neither's spare quota covers the other. */
    static Result split(Room room, Mode mode) {
        BigDecimal elecExcess = room.elecUsed().subtract(room.elecQuota()).max(BigDecimal.ZERO);
        BigDecimal waterExcess = room.waterUsed().subtract(room.waterQuota()).max(BigDecimal.ZERO);
        long elecAmount = elecExcess.multiply(room.elecPrice()).setScale(0, RoundingMode.HALF_UP).longValueExact();
        long waterAmount = waterExcess.multiply(room.waterPrice()).setScale(0, RoundingMode.HALF_UP).longValueExact();
        long total = elecAmount + waterAmount;
        long sumNights = room.stays().stream().mapToLong(Stay::nights).sum();
        List<Share> shares = new ArrayList<>();
        if (sumNights > 0) {
            // EQUAL: one part per student, on their smallest booking, with all their nights in the room.
            List<Stay> parts = room.stays();
            if (mode == Mode.EQUAL) {
                Map<Long, Stay> byStudent = new LinkedHashMap<>();
                room.stays().stream().sorted(Comparator.comparingLong(Stay::bookingId)).forEach(s -> byStudent.merge(
                        s.studentId(), s, (a, b) -> new Stay(a.bookingId(), a.studentId(), a.nights() + b.nights())));
                parts = new ArrayList<>(byStudent.values());
            }
            long[] weights = parts.stream().mapToLong(s -> mode == Mode.EQUAL ? 1 : s.nights()).toArray();
            long[] ids = parts.stream().mapToLong(Stay::bookingId).toArray();
            long[] amounts = largestRemainder(total, weights, ids);
            for (int i = 0; i < amounts.length; i++) {
                Stay s = parts.get(i);
                shares.add(new Share(s.bookingId(), s.studentId(), s.nights(), amounts[i]));
            }
        }
        return new Result(sumNights, elecExcess, waterExcess, elecAmount, waterAmount, total, shares);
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
