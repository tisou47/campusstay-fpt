package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Plan Task 1: largest-remainder split in thousands, matching to the đồng, ties to the smaller booking id. */
class DamageSplitTest {

    static BigDecimal[] m(long... v) {
        return Arrays.stream(v).mapToObj(BigDecimal::valueOf).toArray(BigDecimal[]::new);
    }

    static long[] l(BigDecimal[] v) {
        return Arrays.stream(v).mapToLong(BigDecimal::longValueExact).toArray();
    }

    // R5: TC-087
    @Test
    void equalByLargestRemainder() {
        assertThat(l(DamageSplit.equal(BigDecimal.valueOf(8_000_000), new long[] {1, 2, 3})))
                .containsExactly(2_667_000, 2_667_000, 2_666_000);
    }

    @Test
    void tiesGoByIdNotPosition() {
        assertThat(l(DamageSplit.equal(BigDecimal.valueOf(8_000_000), new long[] {3, 1, 2})))
                .containsExactly(2_666_000, 2_667_000, 2_667_000);
    }

    @Test
    void oddDongGoToSmallestId() {
        long[] out = l(DamageSplit.equal(BigDecimal.valueOf(1_000_500), new long[] {5, 6}));
        assertThat(out[0] + out[1]).isEqualTo(1_000_500);
        assertThat(out[0]).isEqualTo(500_500);
    }

    @Test
    void onePerson() {
        assertThat(l(DamageSplit.equal(BigDecimal.valueOf(500_000), new long[] {9}))).containsExactly(500_000);
    }

    @Test
    void scaleByOldShares() {
        assertThat(l(DamageSplit.scale(BigDecimal.valueOf(6_000_000), m(2_667_000, 2_667_000, 2_666_000), new long[] {1, 2, 3})))
                .containsExactly(2_000_000, 2_000_000, 2_000_000);
        assertThat(l(DamageSplit.scale(BigDecimal.ZERO, m(2_667_000, 2_667_000, 2_666_000), new long[] {1, 2, 3})))
                .containsExactly(0, 0, 0);
        assertThat(l(DamageSplit.scale(BigDecimal.valueOf(3_000_000), m(0, 1_000_000), new long[] {1, 2})))
                .containsExactly(0, 3_000_000);
        assertThat(l(DamageSplit.scale(BigDecimal.valueOf(3_000_000), m(0, 0), new long[] {1, 2}))).containsExactly(0, 0);
    }

    // ---- lát 23, lỗi 70: trọng số theo đồng

    // R5: TC-088
    @Test
    void scale_sharesUnderOneThousand_keepTotal() {
        long[] out = l(DamageSplit.scale(BigDecimal.valueOf(600), m(300, 300), new long[] {1, 2}));
        assertThat(out[0] + out[1]).isEqualTo(600);
    }

    @Test
    void scale_proportional() {
        assertThat(l(DamageSplit.scale(BigDecimal.valueOf(150_000), m(200_000, 100_000), new long[] {1, 2})))
                .containsExactly(100_000, 50_000);
    }
}
