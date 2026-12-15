package vn.edu.fpt.campusstay.inventory;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TermOrderTest {

    // R5: TC-045
    @Test
    void previous_crossesYearBoundary() {
        assertThat(TermOrder.previous(Season.SPRING, 2027)).isEqualTo(new TermOrder.Key(Season.FALL, 2026));
        assertThat(TermOrder.previous(Season.SUMMER, 2027)).isEqualTo(new TermOrder.Key(Season.SPRING, 2027));
        assertThat(TermOrder.previous(Season.FALL, 2026)).isEqualTo(new TermOrder.Key(Season.SUMMER, 2026));
    }

    @Test
    void codeAndDisplayName() {
        assertThat(Season.FALL.code(2026)).isEqualTo("FALL_2026");
        assertThat(Season.FALL.displayName(2026)).isEqualTo("Fall2026");
        assertThat(Season.SUMMER.displayName(2027)).isEqualTo("Summer2027");
    }
}
