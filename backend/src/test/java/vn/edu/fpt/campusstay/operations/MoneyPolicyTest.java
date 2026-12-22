package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec §7 and test 6 (unit): day counts, pro-rata refunds and room price differences, worked by hand. */
class MoneyPolicyTest {

    static final LocalDate START = LocalDate.parse("2027-01-04");
    static final LocalDate END = LocalDate.parse("2027-04-30");

    @Test
    void dayCounts_clampedToTheTerm() {
        assertThat(MoneyPolicy.total(START, END)).isEqualTo(116);
        assertThat(MoneyPolicy.remaining(START, END, LocalDate.parse("2027-03-01"))).isEqualTo(60);
        assertThat(MoneyPolicy.remaining(START, END, LocalDate.parse("2026-12-20"))).isEqualTo(116); // before start
        assertThat(MoneyPolicy.remaining(START, END, END)).isZero();
        assertThat(MoneyPolicy.remaining(START, END, LocalDate.parse("2027-05-10"))).isZero();
    }

    // R5: TC-081
    @Test
    void prorata_roundsDownToTheThousand() {
        // 3,000,000 × 60/116 × 50% = 775,862.07 → 775,000
        assertThat(MoneyPolicy.prorata(money(3_000_000), 60, 116, 50)).isEqualByComparingTo("775000");
        assertThat(MoneyPolicy.prorata(money(3_000_000), 116, 116, 100)).isEqualByComparingTo("3000000");
        assertThat(MoneyPolicy.prorata(money(3_000_000), 60, 116, 0)).isEqualByComparingTo("0");
        assertThat(MoneyPolicy.prorata(money(3_000_000), 60, 0, 50)).isEqualByComparingTo("0");
        assertThat(MoneyPolicy.prorata(BigDecimal.ZERO, 60, 116, 50)).isEqualByComparingTo("0");
    }

    /** Đợt 2: the term is 120 days, 90 are left from the move-in day. Without one the price is not even rounded. */
    @Test
    void priceFrom_countsFromTheMoveInDay() {
        LocalDate start = LocalDate.parse("2027-01-01");
        LocalDate end = LocalDate.parse("2027-05-01");
        assertThat(MoneyPolicy.priceFrom(money(6_000_000), start, end, LocalDate.parse("2027-01-31"))).isEqualByComparingTo("4500000");
        assertThat(MoneyPolicy.priceFrom(money(1_234_567), start, end, null)).isEqualByComparingTo("1234567");
        assertThat(MoneyPolicy.priceFrom(money(1_234_567), start, end, start)).isEqualByComparingTo("1234567");
    }

    // R5: TC-073
    @Test
    void roomDiff_signedAndRoundedTowardZero() {
        // (4,200,000 − 3,000,000) × 60/116 = 620,689.66 → 620,000
        assertThat(MoneyPolicy.roomDiff(money(3_000_000), money(4_200_000), 60, 116)).isEqualByComparingTo("620000");
        assertThat(MoneyPolicy.roomDiff(money(4_200_000), money(3_000_000), 60, 116)).isEqualByComparingTo("-620000");
        assertThat(MoneyPolicy.roomDiff(money(3_000_000), money(3_000_000), 60, 116)).isEqualByComparingTo("0");
        assertThat(MoneyPolicy.roomDiff(money(3_000_000), money(4_200_000), 0, 116)).isEqualByComparingTo("0");
    }

    /** Slice 14 plan, variant (b): FALL ends 31/12/2026, 24 grace hours → the grace day is 02/01/2027. */
    @Test
    void overstayDays_fromTheGraceDay() {
        LocalDate grace = MoneyPolicy.graceDay(LocalDate.parse("2026-12-31"), 24);
        assertThat(grace).isEqualTo(LocalDate.parse("2027-01-02"));
        assertThat(MoneyPolicy.graceDay(LocalDate.parse("2026-12-31"), 36)).isEqualTo(LocalDate.parse("2027-01-02"));
        assertThat(MoneyPolicy.graceDay(LocalDate.parse("2026-12-31"), 0)).isEqualTo(LocalDate.parse("2027-01-01"));
        assertThat(MoneyPolicy.overstayDays(grace, LocalDate.parse("2027-01-01"))).isZero();
        assertThat(MoneyPolicy.overstayDays(grace, LocalDate.parse("2027-01-02"))).isZero();
        assertThat(MoneyPolicy.overstayDays(grace, LocalDate.parse("2027-01-03"))).isEqualTo(1);
        assertThat(MoneyPolicy.overstayDays(grace, LocalDate.parse("2027-01-05"))).isEqualTo(3);
    }

    // R5: TC-080
    @Test
    void overstay_dayRateRoundedThenTimesRate() {
        // 3,000,000 / 115 = 26,086.9 → 26,000 a day; × 3 days × 1.5 = 117,000; × 1 day × 1.5 = 39,000
        assertThat(MoneyPolicy.overstay(money(3_000_000), 115, 3, new BigDecimal("1.5"))).isEqualByComparingTo("117000");
        assertThat(MoneyPolicy.overstay(money(3_000_000), 115, 1, new BigDecimal("1.5"))).isEqualByComparingTo("39000");
        assertThat(MoneyPolicy.overstay(money(3_000_000), 115, 0, new BigDecimal("1.5"))).isEqualByComparingTo("0");
        assertThat(MoneyPolicy.overstay(money(3_000_000), 0, 3, new BigDecimal("1.5"))).isEqualByComparingTo("0");
        // 26,000 × 1 × 1.25 = 32,500 → 32,000
        assertThat(MoneyPolicy.overstay(money(3_000_000), 115, 1, new BigDecimal("1.25"))).isEqualByComparingTo("32000");
    }

    static BigDecimal money(long v) {
        return BigDecimal.valueOf(v);
    }
}
