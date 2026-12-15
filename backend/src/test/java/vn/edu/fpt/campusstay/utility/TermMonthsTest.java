package vn.edu.fpt.campusstay.utility;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Lát 24 spec §4.1: a month belongs to the term holding most of its days. */
class TermMonthsTest {

    TermMonths.Span fall = new TermMonths.Span(1, LocalDate.of(2026, 9, 7), LocalDate.of(2026, 12, 31));
    TermMonths.Span spring = new TermMonths.Span(2, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 4, 30));

    private static List<YearMonth> months(int year, int from, int to) {
        return java.util.stream.IntStream.rangeClosed(from, to).mapToObj(m -> YearMonth.of(year, m)).toList();
    }

    // R5: TC-096
    @Test
    void fall_septToDec() {
        assertThat(TermMonths.of(fall, List.of(fall, spring))).isEqualTo(months(2026, 9, 12));
    }

    @Test
    void fallEnding30Dec_sameMonths() {
        TermMonths.Span f = new TermMonths.Span(1, LocalDate.of(2026, 9, 7), LocalDate.of(2026, 12, 30));
        assertThat(TermMonths.of(f, List.of(f, spring))).isEqualTo(months(2026, 9, 12));
    }

    @Test
    void spring_janToApr() {
        assertThat(TermMonths.of(spring, List.of(fall, spring))).isEqualTo(months(2027, 1, 4));
    }

    @Test
    void monthOfNoTerm_empty() {
        assertThat(TermMonths.termOf(YearMonth.of(2026, 8), List.of(fall, spring))).isEmpty();
    }

    @Test
    void majorityWins() {
        TermMonths.Span a = new TermMonths.Span(1, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 10));
        TermMonths.Span b = new TermMonths.Span(2, LocalDate.of(2027, 1, 11), LocalDate.of(2027, 4, 30));
        assertThat(TermMonths.termOf(YearMonth.of(2027, 1), List.of(a, b))).contains(2L);
        assertThat(TermMonths.of(a, List.of(a, b))).isEmpty();
    }

    @Test
    void tie_earlierStartWins() {
        TermMonths.Span a = new TermMonths.Span(1, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 14));
        TermMonths.Span b = new TermMonths.Span(2, LocalDate.of(2027, 2, 15), LocalDate.of(2027, 4, 30));
        assertThat(TermMonths.termOf(YearMonth.of(2027, 2), List.of(b, a))).contains(1L);
    }
}
