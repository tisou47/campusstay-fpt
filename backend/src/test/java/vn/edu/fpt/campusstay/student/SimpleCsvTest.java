package vn.edu.fpt.campusstay.student;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SimpleCsvTest {

    @Test
    void parsesQuotesEscapedQuotesAndLineEndings() {
        assertThat(SimpleCsv.parse("a,b\r\n\"x, y\",\"say \"\"hi\"\"\"\nlast,\n")).containsExactly(
                List.of("a", "b"), List.of("x, y", "say \"hi\""), List.of("last", ""));
    }

    @Test
    void quotedNewlineStaysInCell_andNoTrailingNewlineIsFine() {
        assertThat(SimpleCsv.parse("\"a\nb\",c")).containsExactly(List.of("a\nb", "c"));
    }

    @Test
    void emptyInput_noRows() {
        assertThat(SimpleCsv.parse("")).isEmpty();
    }
}
