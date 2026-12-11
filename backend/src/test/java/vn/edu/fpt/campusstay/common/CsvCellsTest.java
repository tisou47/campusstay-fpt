package vn.edu.fpt.campusstay.common;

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

    /** Slice 14 spec 6.3 (v1 finding 52): a leading tab or CR also starts a formula in some spreadsheet apps. */
    @Test
    void tabAndCarriageReturnStartersGetAQuoteAndTabsAreQuoted() {
        assertThat(CsvCells.cell("\t=1+1")).isEqualTo("\"'\t=1+1\"");
        assertThat(CsvCells.cell("\r=1+1")).isEqualTo("\"'\r=1+1\"");
        assertThat(CsvCells.cell("a\tb")).isEqualTo("\"a\tb\"");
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
