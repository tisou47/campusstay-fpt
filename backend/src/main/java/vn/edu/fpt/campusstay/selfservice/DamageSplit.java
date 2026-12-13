package vn.edu.fpt.campusstay.selfservice;

import vn.edu.fpt.campusstay.utility.UtilitySplit;

import java.math.BigDecimal;
import java.util.Arrays;

/**
 * Slice 14 spec 3.3: a damage amount split by largest remainder in thousands of đồng (ties: the smaller booking id),
 * the đồng below a thousand to the smallest id that has a part, so the parts add up to the total exactly.
 */
final class DamageSplit {

    private DamageSplit() {}

    static BigDecimal[] equal(BigDecimal total, long[] bookingIds) {
        long[] weights = new long[bookingIds.length];
        Arrays.fill(weights, 1);
        return split(total, weights, bookingIds);
    }

    /** {@code newTotal} split in proportion to the old shares, weighed in đồng (plan ruling 8, lát 23 lỗi 70); all zero when every old share is. */
    static BigDecimal[] scale(BigDecimal newTotal, BigDecimal[] oldShares, long[] bookingIds) {
        long[] weights = Arrays.stream(oldShares).mapToLong(BigDecimal::longValueExact).toArray();
        return split(newTotal, weights, bookingIds);
    }

    private static BigDecimal[] split(BigDecimal total, long[] weights, long[] ids) {
        BigDecimal[] out = new BigDecimal[ids.length];
        Arrays.fill(out, BigDecimal.ZERO);
        if (Arrays.stream(weights).sum() <= 0) {
            return out;
        }
        long dong = total.longValueExact();
        long[] thousands = UtilitySplit.largestRemainder(dong / 1000, weights, ids);
        int first = -1;
        for (int i = 0; i < ids.length; i++) {
            out[i] = BigDecimal.valueOf(thousands[i] * 1000);
            if (weights[i] > 0 && (first < 0 || ids[i] < ids[first])) {
                first = i;
            }
        }
        out[first] = out[first].add(BigDecimal.valueOf(dong % 1000));
        return out;
    }
}
