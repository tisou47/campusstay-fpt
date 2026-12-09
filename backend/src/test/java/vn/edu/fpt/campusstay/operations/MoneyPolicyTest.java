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

    @Test
    void prorata_roundsDownToTheThousand() {
        // 3,000,000 × 60/116 × 50% = 775,862.07 → 775,000
        assertThat(MoneyPolicy.prorata(money(3_000_000), 60, 116, 50)).isEqualByComparingTo("775000");
        assertThat(MoneyPolicy.prorata(money(3_000_000), 116, 116, 100)).isEqualByComparingTo("3000000");
        assertThat(MoneyPolicy.prorata(money(3_000_000), 60, 116, 0)).isEqualByComparingTo("0");
        assertThat(MoneyPolicy.prorata(money(3_000_000), 60, 0, 50)).isEqualByComparingTo("0");
        assertThat(MoneyPolicy.prorata(BigDecimal.ZERO, 60, 116, 50)).isEqualByComparingTo("0");
    }

    @Test
    void roomDiff_signedAndRoundedTowardZero() {
        // (4,200,000 − 3,000,000) × 60/116 = 620,689.66 → 620,000
        assertThat(MoneyPolicy.roomDiff(money(3_000_000), money(4_200_000), 60, 116)).isEqualByComparingTo("620000");
        assertThat(MoneyPolicy.roomDiff(money(4_200_000), money(3_000_000), 60, 116)).isEqualByComparingTo("-620000");
        assertThat(MoneyPolicy.roomDiff(money(3_000_000), money(3_000_000), 60, 116)).isEqualByComparingTo("0");
        assertThat(MoneyPolicy.roomDiff(money(3_000_000), money(4_200_000), 0, 116)).isEqualByComparingTo("0");
    }

    static BigDecimal money(long v) {
        return BigDecimal.valueOf(v);
    }
}
