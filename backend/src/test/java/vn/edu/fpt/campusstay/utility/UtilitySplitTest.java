package vn.edu.fpt.campusstay.utility;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec slice 8 §9 tests 1–5 (unit parts). */
class UtilitySplitTest {

    private static final YearMonth NOV = YearMonth.of(2026, 11);

    private static List<UtilitySplit.Stay> stays(long... nights) {
        List<UtilitySplit.Stay> out = new ArrayList<>();
        for (int i = 0; i < nights.length; i++) {
            out.add(new UtilitySplit.Stay(i + 1, 100 + i, nights[i]));
        }
        return out;
    }

    private static UtilitySplit.Room room(String elecUsed, String waterUsed, String elecQuota, String waterQuota,
                                          List<UtilitySplit.Stay> stays) {
        return new UtilitySplit.Room(new BigDecimal(elecUsed), new BigDecimal(waterUsed), new BigDecimal(elecQuota),
                new BigDecimal(waterQuota), 30, BigDecimal.valueOf(3500), BigDecimal.valueOf(15000), stays);
    }

    @Test
    void handExample_fourFullMonth() {
        UtilitySplit.Result r = UtilitySplit.split(room("260", "0", "50", "4", stays(30, 30, 30, 30)));
        assertThat(r.elecExcess()).isEqualByComparingTo("60.00");
        assertThat(r.elecAmount()).isEqualTo(210_000);
        assertThat(r.total()).isEqualTo(210_000);
        assertThat(r.shares()).extracting(UtilitySplit.Share::amount).containsOnly(52_500L);
    }

    @Test
    void handExample_withWater() {
        UtilitySplit.Result r = UtilitySplit.split(room("260", "18.5", "50", "4", stays(30, 30, 30, 30)));
        assertThat(r.waterExcess()).isEqualByComparingTo("2.50");
        assertThat(r.waterAmount()).isEqualTo(37_500);
        assertThat(r.total()).isEqualTo(247_500);
        assertThat(r.shares()).extracting(UtilitySplit.Share::amount).containsOnly(61_875L);
    }

    @Test
    void largestRemainder_threeEqual() {
        long[] out = UtilitySplit.largestRemainder(100_000, new long[]{10, 10, 10}, new long[]{7, 3, 5});
        assertThat(out).containsExactly(33_333, 33_334, 33_333);
    }

    @Test
    void largestRemainder_tieSmallerIdFirst() {
        long[] out = UtilitySplit.largestRemainder(2, new long[]{1, 1, 1}, new long[]{9, 4, 6});
        assertThat(out).containsExactly(0, 1, 1);
    }

    @Test
    void property_1000runs_seed42() {
        Random random = new Random(42);
        for (int run = 0; run < 1000; run++) {
            int n = 1 + random.nextInt(8);
            long[] weights = new long[n];
            long[] ids = new long[n];
            long sum = 0;
            for (int i = 0; i < n; i++) {
                weights[i] = random.nextInt(32);
                ids[i] = random.nextInt(1000);
                sum += weights[i];
            }
            if (sum == 0) {
                weights[0] = 1;
                sum = 1;
            }
            long total = random.nextInt(5_000_001);
            long[] out = UtilitySplit.largestRemainder(total, weights, ids);
            assertThat(java.util.Arrays.stream(out).sum()).as("run %d", run).isEqualTo(total);
            for (int i = 0; i < n; i++) {
                assertThat(out[i]).isGreaterThanOrEqualTo(0);
                assertThat(Math.abs(out[i] * sum - total * weights[i])).as("run %d share %d", run, i).isLessThan(sum);
            }
        }
    }

    @Test
    void nights_in10_out20() {
        assertThat(UtilitySplit.nights(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 20), NOV)).isEqualTo(10);
    }

    @Test
    void nights_transferDay15() {
        assertThat(UtilitySplit.nights(LocalDate.of(2026, 9, 7), LocalDate.of(2026, 11, 15), NOV)).isEqualTo(14);
        assertThat(UtilitySplit.nights(LocalDate.of(2026, 11, 15), null, NOV)).isEqualTo(16);
    }

    @Test
    void nights_neverCheckedIn() {
        assertThat(UtilitySplit.nights(null, null, NOV)).isZero();
    }

    @Test
    void nights_spanAcrossMonths() {
        assertThat(UtilitySplit.nights(LocalDate.of(2026, 9, 7), null, NOV)).isEqualTo(30);
        assertThat(UtilitySplit.nights(LocalDate.of(2026, 12, 1), null, NOV)).isZero();
        assertThat(UtilitySplit.nights(LocalDate.of(2026, 9, 7), LocalDate.of(2026, 11, 1), NOV)).isZero();
    }

    @Test
    void quotaBySumOfNights_twoOfFour() {
        UtilitySplit.Result r = UtilitySplit.split(room("150", "0", "50", "4", stays(30, 30)));
        assertThat(r.totalNights()).isEqualTo(60);
        assertThat(r.elecQuota()).isEqualByComparingTo("100.00");
        assertThat(r.elecAmount()).isEqualTo(175_000);
    }

    @Test
    void usageBelowQuota_zero() {
        UtilitySplit.Result r = UtilitySplit.split(room("100", "10", "50", "4", stays(30, 30, 30)));
        assertThat(r.total()).isZero();
        assertThat(r.elecExcess()).isEqualByComparingTo("0");
        assertThat(r.shares()).extracting(UtilitySplit.Share::amount).containsOnly(0L);
    }

    @Test
    void emptyRoom_noShares() {
        UtilitySplit.Result r = UtilitySplit.split(room("100", "0", "50", "4", List.of()));
        assertThat(r.totalNights()).isZero();
        assertThat(r.total()).isEqualTo(350_000);
        assertThat(r.shares()).isEmpty();
    }

    @Test
    void fractionalQuota_roundsOnceHalfUp() {
        // 1 person × 10 nights of 30, quota 50 → Q = 16.666…; used 20 → E = 3.333… × 3500 = 11666.67 → 11667.
        UtilitySplit.Result r = UtilitySplit.split(room("20", "0", "50", "4", stays(10)));
        assertThat(r.elecQuota()).isEqualByComparingTo("16.67");
        assertThat(r.elecAmount()).isEqualTo(11_667);
    }
}
