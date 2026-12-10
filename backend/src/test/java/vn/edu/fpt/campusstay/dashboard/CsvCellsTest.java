package vn.edu.fpt.campusstay.dashboard;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvCellsTest {

    @Test
    void formulaStartersGetAQuote() {
        assertThat(CsvCells.cell("=1+1")).isEqualTo("'=1+1");
        assertThat(CsvCells.cell("+84")).isEqualTo("'+84");
        assertThat(CsvCells.cell("-5")).isEqualTo("'-5");
        assertThat(CsvCells.cell("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(CsvCells.cell("Trần Thị Ánh")).isEqualTo("Trần Thị Ánh");
        assertThat(CsvCells.cell(null)).isEmpty();
    }

    @Test
    void commasQuotesAndNewlinesAreQuoted() {
        assertThat(CsvCells.cell("a,b")).isEqualTo("\"a,b\"");
        assertThat(CsvCells.cell("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(CsvCells.cell("x\ny")).isEqualTo("\"x\ny\"");
        assertThat(CsvCells.row(Arrays.asList("a", null, "=b"))).isEqualTo("a,,'=b");
        assertThat(CsvCells.row(List.of())).isEmpty();
    }
}
