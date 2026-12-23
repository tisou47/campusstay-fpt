package vn.edu.fpt.campusstay.payment;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.payment.BankStatement.Line;
import vn.edu.fpt.campusstay.payment.StatementMatcher.Difference;
import vn.edu.fpt.campusstay.payment.StatementMatcher.Kind;
import vn.edu.fpt.campusstay.payment.StatementMatcher.Recorded;
import vn.edu.fpt.campusstay.payment.StatementMatcher.Result;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class StatementMatcherTest {

    static LocalDate day(int d) {
        return LocalDate.of(2026, 11, d);
    }

    static Line line(int row, int day, String ref, long amount, String content) {
        return new Line(row, day(day), ref, BigDecimal.valueOf(amount), content);
    }

    static Recorded tx(long id, int day, String ref, long amount, String... codes) {
        return new Recorded(id, day(day), ref, BigDecimal.valueOf(amount), Set.of(codes));
    }

    static Result match(List<Line> lines, List<Recorded> recorded) {
        return StatementMatcher.match(lines, recorded, day(1), day(10));
    }

    @Test
    void sameReferenceAndAmount_match_whateverTheDay() {
        Result r = match(List.of(line(2, 3, "A", 100, "")), List.of(tx(1, 20, "A", 100)));
        assertThat(r).isEqualTo(new Result(List.of(1L), 0, List.of()));
    }

    @Test
    void sameReferenceOtherAmount_differs() {
        Line l = line(2, 3, "A", 100, "");
        Recorded t = tx(1, 3, "A", 90);
        assertThat(match(List.of(l), List.of(t)).differences()).containsExactly(new Difference(Kind.AMOUNT_DIFFERS, l, t));
    }

    @Test
    void theExactOneOfARepeatedReference_isTakenFirst() {
        Line wrong = line(2, 3, "A", 100, "");
        Line right = line(3, 3, "A", 90, "");
        Result r = match(List.of(wrong, right), List.of(tx(1, 3, "A", 90)));
        assertThat(r.matched()).hasSize(1);
        assertThat(r.differences()).containsExactly(new Difference(Kind.MISSING, wrong, null));
    }

    @Test
    void otherReference_matchesByInvoiceAmountAndNearDay() {
        assertThat(match(List.of(line(2, 3, "BANK1", 100, "SEVQR cs00000001 tien phong")), List.of(tx(1, 4, "X", 100, "CS00000001")))
                .matched()).hasSize(1);
        assertThat(match(List.of(line(2, 3, null, 100, "CS00000001")), List.of(tx(1, 3, null, 100, "CS00000001"))).matched()).hasSize(1);
    }

    @Test
    void notTheSame_whenDayAmountOrInvoiceIsOff() {
        List<Line> bank = List.of(line(2, 3, "B", 100, "CS00000001"));
        for (Recorded t : List.of(tx(1, 5, "X", 100, "CS00000001"), tx(1, 3, "X", 99, "CS00000001"), tx(1, 3, "X", 100, "CS00000002"),
                tx(1, 3, "X", 100), tx(1, 3, "X", 100, "CS00000001", "CS00000002"))) {
            assertThat(match(bank, List.of(t)).differences()).extracting(Difference::kind).containsExactly(Kind.MISSING, Kind.NOT_IN_BANK);
        }
    }

    @Test
    void severalCandidates_areLeftToAPerson() {
        Result two = match(List.of(line(2, 3, "B", 100, "CS00000001")), List.of(tx(1, 3, "X", 100, "CS00000001"), tx(2, 3, "Y", 100, "CS00000001")));
        assertThat(two.matched()).isEmpty();
        assertThat(two.differences()).extracting(Difference::kind).containsExactly(Kind.MISSING, Kind.NOT_IN_BANK, Kind.NOT_IN_BANK);
        Result twice = match(List.of(line(2, 3, "B", 100, "CS00000001"), line(3, 3, "C", 100, "CS00000001")), List.of(tx(1, 3, "X", 100, "CS00000001")));
        assertThat(twice.matched()).isEmpty();
        assertThat(twice.differences()).hasSize(3);
    }

    @Test
    void aroundMidnight_theDayOutsideTheRangeStillMatches_butIsNeverReported() {
        // Recorded at 23:59 on the 10th, on the statement of the 11th; the other end the same way.
        Result r = match(List.of(line(2, 11, "B", 100, "CS00000001"), line(3, 11, "C", 5, ""), line(4, 12, "D", 6, "")),
                List.of(tx(1, 10, "X", 100, "CS00000001"), tx(2, 30, "Z", 7)));
        assertThat(r).isEqualTo(new Result(List.of(1L), 2, List.of()));
        assertThat(match(List.of(line(2, 1, "B", 1, "")), List.of(tx(3, 10, "K", 2))).differences())
                .extracting(Difference::kind, d -> d.line() == null ? null : d.line().row(), d -> d.recorded() == null ? null : d.recorded().id())
                .containsExactly(tuple(Kind.MISSING, 2, null), tuple(Kind.NOT_IN_BANK, null, 3L));
    }

    @Test
    void bothOutsideTheRange_countNowhere() {
        assertThat(match(List.of(line(2, 11, "A", 100, "")), List.of(tx(1, 11, "A", 100)))).isEqualTo(new Result(List.of(), 1, List.of()));
    }
}
