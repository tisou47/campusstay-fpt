package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Lát 26 dòng 75: a note is as long as the characters a person sees, as Flutter's maxLength counts them. */
class MaxCharsValidatorTest {

    static boolean valid(String s) {
        return MaxCharsValidator.count(s) <= 500;
    }

    @Test
    void familyEmojiCountsAsOne() {
        assertThat(valid("👨‍👩‍👧".repeat(500))).isTrue();
    }

    @Test
    void plainLettersOverTheLimit() {
        assertThat(valid("a".repeat(501))).isFalse();
    }

    @Test
    void flagCountsAsOne() {
        assertThat(valid("a".repeat(499) + "🇻🇳")).isTrue();
    }

    @Test
    void nullIsValid() {
        assertThat(new MaxCharsValidator().isValid(null, null)).isTrue();
    }
}
