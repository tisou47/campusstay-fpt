package vn.edu.fpt.campusstay.student;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StudentCodesTest {

    // R5: TC-003
    @Test
    void normalize_trimsAndUppercases() {
        assertThat(StudentCodes.normalize("  se180123 ")).isEqualTo("SE180123");
    }

    // R5: TC-052
    @Test
    void derive_majorAndCohortFromConventionalCode() {
        assertThat(StudentCodes.derive("SE180123")).contains(new StudentCodes.Derived("SE", "K18"));
    }

    @Test
    void derive_nothingWhenCodeDoesNotFollowConvention() {
        assertThat(StudentCodes.derive("12345678")).isEmpty();
        assertThat(StudentCodes.derive("S1234567")).isEmpty();
    }
}
