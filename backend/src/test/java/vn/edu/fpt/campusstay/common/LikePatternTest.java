package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LikePatternTest {

    @Test
    void escapesWildcardsAndBackslash() {
        assertThat(LikePattern.contains("50%_a\\")).isEqualTo("%50\\%\\_a\\\\%");
    }

    @Test
    void trimsAndLowercases() {
        assertThat(LikePattern.contains(" AB ")).isEqualTo("%ab%");
    }
}
