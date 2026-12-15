package vn.edu.fpt.campusstay.utility;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Lát 24 spec §4.2–4.4: the room's term quota, its excess and the split by nights or equally. */
class UtilitySplitTest {

    private static final YearMonth NOV = YearMonth.of(2026, 11);

    private static List<UtilitySplit.Stay> stays(long... nights) {
        List<UtilitySplit.Stay> out = new ArrayList<>();
        for (int i = 0; i < nights.length; i++) {
            out.add(new UtilitySplit.Stay(i + 1, 100 + i, nights[i]));
        }
        return out;
    }

    /** Quota 200 kWh and 12 m³ per room per term, prices 2.500 and 10.000 (spec §2). */
    private static UtilitySplit.Room room(String elecUsed, String waterUsed, List<UtilitySplit.Stay> stays) {
        return new UtilitySplit.Room(new BigDecimal(elecUsed), new BigDecimal(waterUsed), BigDecimal.valueOf(200),
                BigDecimal.valueOf(12), BigDecimal.valueOf(2500), BigDecimal.valueOf(10000), stays);
    }

    // R5: TC-101
    @Test
    void spec44_nights() {
        // A, B, D 116 nights each, C 55 (left 01/11): 403 nights. 180.000 × 116 / 403 = 51.811 r 167; × 55 / 403 = 24.565
        // r 305. Two đồng left: C (largest remainder), then A (ties B and D, smallest booking id).
        UtilitySplit.Result r = UtilitySplit.split(room("260", "15", stays(116, 116, 55, 116)), UtilitySplit.Mode.NIGHTS);
        assertThat(r.totalNights()).isEqualTo(403);
        assertThat(r.elecExcess()).isEqualByComparingTo("60");
        assertThat(r.waterExcess()).isEqualByComparingTo("3");
        assertThat(r.elecAmount()).isEqualTo(150_000);
        assertThat(r.waterAmount()).isEqualTo(30_000);
        assertThat(r.total()).isEqualTo(180_000);
        assertThat(r.shares()).extracting(UtilitySplit.Share::amount).containsExactly(51_812L, 51_811L, 24_566L, 51_811L);
    }

    @Test
    void spec44_equal() {
        UtilitySplit.Result r = UtilitySplit.split(room("260", "15", stays(116, 116, 55, 116)), UtilitySplit.Mode.EQUAL);
        assertThat(r.shares()).extracting(UtilitySplit.Share::amount).containsExactly(45_000L, 45_000L, 45_000L, 45_000L);
    }

    @Test
    void equal_threePeople() {
        // 100.000 kWh-đồng: 240 kWh → 40 × 2.500 = 100.000; the extra đồng to the smallest booking id.
        UtilitySplit.Result r = UtilitySplit.split(room("240", "0", stays(10, 50, 30)), UtilitySplit.Mode.EQUAL);
        assertThat(r.total()).isEqualTo(100_000);
        assertThat(r.shares()).extracting(UtilitySplit.Share::amount).containsExactly(33_334L, 33_333L, 33_333L);
    }

    @Test
    void equal_studentWithTwoBookings_countsOnce() {
        List<UtilitySplit.Stay> s = List.of(new UtilitySplit.Stay(1, 10, 30), new UtilitySplit.Stay(2, 10, 20),
                new UtilitySplit.Stay(3, 11, 50));
        UtilitySplit.Result r = UtilitySplit.split(room("236", "0", s), UtilitySplit.Mode.EQUAL); // 36 × 2.500 = 90.000
        assertThat(r.shares()).containsExactly(new UtilitySplit.Share(1, 10, 50, 45_000), new UtilitySplit.Share(3, 11, 50, 45_000));
    }

    @Test
    void elecAndWaterSeparate() {
        UtilitySplit.Result r = UtilitySplit.split(room("150", "20", stays(116)), UtilitySplit.Mode.NIGHTS);
        assertThat(r.elecExcess()).isEqualByComparingTo("0");
        assertThat(r.elecAmount()).isZero();
        assertThat(r.waterAmount()).isEqualTo(80_000);
        assertThat(r.total()).isEqualTo(80_000);
    }

    // R5: TC-102
    @Test
    void underQuota_zero() {
        UtilitySplit.Result r = UtilitySplit.split(room("199", "11.9", stays(116, 116)), UtilitySplit.Mode.NIGHTS);
        assertThat(r.total()).isZero();
        assertThat(r.shares()).extracting(UtilitySplit.Share::amount).containsOnly(0L);
    }

    @Test
    void oddPrice_roundsHalfUpOnce() {
        UtilitySplit.Room room = new UtilitySplit.Room(new BigDecimal("200.5"), BigDecimal.ZERO, BigDecimal.valueOf(200),
                BigDecimal.valueOf(12), BigDecimal.valueOf(3333), BigDecimal.valueOf(10000), stays(116));
        assertThat(UtilitySplit.split(room, UtilitySplit.Mode.NIGHTS).elecAmount()).isEqualTo(1_667); // 0,5 × 3.333 = 1.666,5
    }

    @Test
    void noNights_noShares() {
        UtilitySplit.Result r = UtilitySplit.split(room("300", "0", List.of()), UtilitySplit.Mode.NIGHTS);
        assertThat(r.totalNights()).isZero();
        assertThat(r.total()).isEqualTo(250_000);
        assertThat(r.shares()).isEmpty();
    }

    @Test
    void nights_spec44_C() {
        long n = 0;
        for (int m = 9; m <= 12; m++) {
            n += UtilitySplit.nights(LocalDate.of(2026, 9, 7), LocalDate.of(2026, 11, 1), YearMonth.of(2026, m));
        }
        assertThat(n).isEqualTo(55);
    }

    @Test
    void property_1000runs_seed42() {
        Random random = new Random(42);
        for (int run = 0; run < 1000; run++) {
            int n = 1 + random.nextInt(8);
            List<UtilitySplit.Stay> s = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                s.add(new UtilitySplit.Stay(i + 1, 100 + random.nextInt(4), 1 + random.nextInt(120)));
            }
            UtilitySplit.Room room = room(String.valueOf(random.nextInt(3000)), String.valueOf(random.nextInt(200)), s);
            for (UtilitySplit.Mode mode : UtilitySplit.Mode.values()) {
                UtilitySplit.Result r = UtilitySplit.split(room, mode);
                assertThat(r.shares().stream().mapToLong(UtilitySplit.Share::amount).sum()).as("run %d %s", run, mode)
                        .isEqualTo(r.total());
                assertThat(r.shares()).allMatch(x -> x.amount() >= 0);
            }
        }
    }

    // R5: TC-103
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
}
