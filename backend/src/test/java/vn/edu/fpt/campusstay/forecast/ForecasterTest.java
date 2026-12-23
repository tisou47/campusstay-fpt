package vn.edu.fpt.campusstay.forecast;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.forecast.Forecaster.CellResult;
import vn.edu.fpt.campusstay.forecast.ForecastView.Check;
import vn.edu.fpt.campusstay.forecast.Forecaster.Paid;
import vn.edu.fpt.campusstay.forecast.ForecastView.Phase;
import vn.edu.fpt.campusstay.forecast.Forecaster.Result;
import vn.edu.fpt.campusstay.forecast.ForecastView.Rule;
import vn.edu.fpt.campusstay.forecast.ForecastView.RuleKind;
import vn.edu.fpt.campusstay.forecast.PastTerm.Cell;
import vn.edu.fpt.campusstay.forecast.PastTerm.Figures;
import vn.edu.fpt.campusstay.inventory.Season;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static vn.edu.fpt.campusstay.inventory.Season.FALL;
import static vn.edu.fpt.campusstay.inventory.Season.SPRING;
import static vn.edu.fpt.campusstay.inventory.Season.SUMMER;

/** Plan du-bao-ky-toi, Việc 2: the formula with numbers worked out by hand. */
class ForecasterTest {

    private static final Cell A = new Cell(1, Gender.MALE);
    private static final Cell B = new Cell(2, Gender.FEMALE);
    private static final Cell C = new Cell(3, Gender.MALE);
    private static final Paid NOTHING_PAID = new Paid(Phase.BEFORE, Phase.BEFORE, Map.of(), Map.of());

    /** One term whose cells are given as cell, beds, residents, renewals (null: unknown). */
    private static PastTerm term(Season season, int year, Object... cells) {
        Map<Cell, Figures> map = new LinkedHashMap<>();
        for (int i = 0; i < cells.length; i += 4) {
            map.put((Cell) cells[i], new Figures((Integer) cells[i + 1], (Integer) cells[i + 2], (Integer) cells[i + 3]));
        }
        return new PastTerm(season.displayName(year), season, year, true, "Giả lập", true, null, map);
    }

    private static PastTerm late(PastTerm t, Double latePercent) {
        return new PastTerm(t.name(), t.season(), t.year(), t.manual(), t.source(), t.bedsKnown(), latePercent, t.cells());
    }

    private static CellResult cell(Result r, Cell c) {
        return r.cells().stream().filter(x -> x.cell().equals(c)).findFirst().orElseThrow();
    }

    // ---- Q ----

    private static Forecaster.Point p(Season s, int year, Double v) {
        return new Forecaster.Point(s.displayName(year), s, year, v);
    }

    @Test
    void q_sameSeasonLastYear_onlyOnceThereAreThreeValues() {
        List<Forecaster.Point> two = List.of(p(SPRING, 2026, 10.0), p(FALL, 2026, 20.0));
        assertThat(Forecaster.q(SPRING, 2027, two).value()).isEqualTo(15.0);
        assertThat(Forecaster.q(SPRING, 2027, two).rule()).isEqualTo(new Rule(RuleKind.AVERAGE, List.of("Spring2026", "Fall2026")));

        List<Forecaster.Point> three = List.of(p(SPRING, 2026, 10.0), p(SUMMER, 2026, 40.0), p(FALL, 2026, 20.0));
        assertThat(Forecaster.q(SPRING, 2027, three).value()).isEqualTo(10.0);
        assertThat(Forecaster.q(SPRING, 2027, three).rule()).isEqualTo(new Rule(RuleKind.SAME_SEASON, List.of("Spring2026")));
    }

    @Test
    void q_withoutSameSeason_averagesTheLastThree_skippingUnknowns() {
        List<Forecaster.Point> series = List.of(p(FALL, 2025, 99.0), p(SUMMER, 2026, 10.0), p(FALL, 2026, null),
                p(SPRING, 2027, 20.0), p(SUMMER, 2027, 30.0));
        Forecaster.Estimate e = Forecaster.q(FALL, 2027, series);
        assertThat(e.value()).isEqualTo(20.0);
        assertThat(e.rule().terms()).containsExactly("Summer2026", "Spring2027", "Summer2027");
        // Last year's Fall is unknown, so it does not count as "same season".
        assertThat(Forecaster.q(FALL, 2027, series).rule().kind()).isEqualTo(RuleKind.AVERAGE);
        assertThat(Forecaster.q(FALL, 2027, List.of(p(FALL, 2026, null)))).isNull();
    }

    // ---- forecast ----

    @Test
    void oneTerm_withUnknownRenewals_forecastsTheTotal_splitByResidents() {
        List<PastTerm> history = List.of(term(FALL, 2026, A, 10, 6, null, B, 10, 4, null));
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 10, B, 10), NOTHING_PAID);

        assertThat(r.residents()).isEqualTo(10);
        assertThat(r.beds()).isEqualTo(20);
        assertThat(r.rate()).isEqualTo(50.0);
        assertThat(r.renewals()).isNull();
        assertThat(r.fresh()).isNull();
        assertThat(r.renewalRate()).isNull();
        assertThat(r.renewalRule().kind()).isEqualTo(RuleKind.TOTAL_ONLY);
        assertThat(r.freshRule()).isEqualTo(new Rule(RuleKind.TOTAL_ONLY, List.of("Fall2026")));
        assertThat(cell(r, A).residents()).isEqualTo(6);
        assertThat(cell(r, B).residents()).isEqualTo(4);
    }

    @Test
    void twoTerms_average() {
        // Summer: 8 lived, 2 renewed (its Spring is unknown, so no rate). Fall: 10 lived, 4 of them renewed from Summer's 8.
        List<PastTerm> history = List.of(term(SUMMER, 2026, A, 20, 8, 2), term(FALL, 2026, A, 20, 10, 4));
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 20), NOTHING_PAID);

        assertThat(r.renewalRate()).isEqualTo(0.5);
        assertThat(r.renewalRule()).isEqualTo(new Rule(RuleKind.AVERAGE, List.of("Fall2026")));
        assertThat(r.renewals()).isEqualTo(5);                     // 10 × 0.5
        assertThat(r.freshRule()).isEqualTo(new Rule(RuleKind.AVERAGE, List.of("Summer2026", "Fall2026")));
        assertThat(r.fresh()).isEqualTo(6);                        // (6 + 6) / 2
        assertThat(r.residents()).isEqualTo(11);
        assertThat(r.rate()).isEqualTo(55.0);
    }

    @Test
    void sixTerms_theDemoNumbers_sameSeasonForBoth() {
        List<PastTerm> history = List.of(
                late(term(SPRING, 2025, A, 40, 20, null), 10.0),
                late(term(SUMMER, 2025, A, 40, 12, 9), 8.3),
                late(term(FALL, 2025, A, 40, 24, 8), 12.5),
                late(term(SPRING, 2026, A, 40, 26, 17), 7.7),
                late(term(SUMMER, 2026, A, 40, 16, 12), 6.3),
                term(FALL, 2026, A, 40, 30, null));
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 40), NOTHING_PAID);

        assertThat(r.renewalRate()).isCloseTo(17.0 / 24, within(1e-9));
        assertThat(r.renewalRule()).isEqualTo(new Rule(RuleKind.SAME_SEASON, List.of("Spring2026")));
        assertThat(r.renewals()).isEqualTo(21);                    // 30 × 17/24 = 21.25
        assertThat(r.freshRule()).isEqualTo(new Rule(RuleKind.SAME_SEASON, List.of("Spring2026")));
        assertThat(r.fresh()).isEqualTo(9);                        // 26 − 17
        assertThat(r.residents()).isEqualTo(30);                   // 30.25
        assertThat(r.latePercent()).isEqualTo(7.7);
    }

    @Test
    void previousTermEmpty_noRate_noDivisionByZero() {
        List<PastTerm> history = List.of(term(SUMMER, 2026, A, 20, 0, 0), term(FALL, 2026, A, 20, 12, 0));
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 20), NOTHING_PAID);
        // No rate anywhere: the total of past terms stands in.
        assertThat(r.renewalRate()).isNull();
        assertThat(r.renewalRule().kind()).isEqualTo(RuleKind.TOTAL_ONLY);
        assertThat(r.residents()).isEqualTo(6);                    // (0 + 12) / 2
    }

    @Test
    void noHistory_noForecast() {
        assertThat(Forecaster.forecast(SPRING, 2027, List.of(), Map.of(A, 20), NOTHING_PAID)).isNull();
    }

    @Test
    void newStudentsSplitOverOldTerms_loseNobodyToARetiredCell() {
        // New students are split as in Summer2025 and Fall2025, the last terms where they are known; C only exists there.
        List<PastTerm> history = List.of(
                term(SUMMER, 2025, A, 20, 8, 0),
                term(FALL, 2025, A, 20, 4, 2, C, 4, 4, 0),
                term(SPRING, 2026, A, 20, 6, null),
                term(SUMMER, 2026, A, 20, 6, null),
                term(FALL, 2026, A, 20, 6, null));
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 20), NOTHING_PAID);
        assertThat(r.fresh()).isEqualTo(7);                        // (8 + 6) / 2, all of them in A
        assertThat(r.residents()).isEqualTo(9);                    // 6 × 2/8 = 1.5 renewals + 7
        assertThat(r.cells()).extracting(CellResult::cell).containsExactly(A);
    }

    @Test
    void moreThanTheBeds_isCappedAndShort() {
        List<PastTerm> history = List.of(term(FALL, 2026, A, 20, 11, null));
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 8), NOTHING_PAID);
        assertThat(cell(r, A).residents()).isEqualTo(8);
        assertThat(cell(r, A).shortBy()).isEqualTo(3);
        assertThat(r.residents()).isEqualTo(8);
        assertThat(r.rate()).isEqualTo(100.0);
    }

    @Test
    void cellsAreRounded_soTheyAddUpToTheRoundedTotal() {
        List<PastTerm> history = List.of(term(SPRING, 2026, A, 20, 4, null, B, 20, 4, null, C, 20, 3, null),
                term(FALL, 2026, A, 20, 1, null, B, 20, 1, null, C, 20, 1, null));
        // Average total (3 + 11) / 2 = 7, split 5:5:4 of 14 → 2.5, 2.5, 2 → 3, 2, 2 or 2, 3, 2, never 3, 3, 2.
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 20, B, 20, C, 20), NOTHING_PAID);
        assertThat(r.residents()).isEqualTo(7);
        assertThat(r.cells().stream().mapToInt(CellResult::residents).sum()).isEqualTo(7);
        assertThat(cell(r, C).residents()).isEqualTo(2);
    }

    @Test
    void cellsWithoutBeds_stillShowWhatIsShort() {
        List<PastTerm> history = List.of(term(FALL, 2026, A, 20, 4, null, B, 20, 4, null));
        Result r = Forecaster.forecast(SPRING, 2027, history, Map.of(A, 20), NOTHING_PAID);
        assertThat(cell(r, B).beds()).isZero();
        assertThat(cell(r, B).residents()).isZero();
        assertThat(cell(r, B).shortBy()).isEqualTo(4);
        assertThat(r.rate()).isEqualTo(20.0);
    }

    // ---- what has been paid already ----

    private static final List<PastTerm> TWO = List.of(term(SUMMER, 2026, A, 20, 8, 2), term(FALL, 2026, A, 20, 10, 4));

    private Result withPaid(Phase renewal, Phase fresh, int paidRenewals, int paidFresh) {
        return Forecaster.forecast(SPRING, 2027, TWO, Map.of(A, 20),
                new Paid(renewal, fresh, Map.of(A, paidRenewals), Map.of(A, paidFresh)));
    }

    @Test
    void beforeAndDuringARound_neverBelowWhatIsPaid() {
        // Forecast alone: 5 renewals, 6 new.
        for (Phase phase : List.of(Phase.BEFORE, Phase.OPEN)) {
            Result more = withPaid(phase, phase, 7, 9);
            assertThat(more.renewals()).isEqualTo(7);
            assertThat(more.fresh()).isEqualTo(9);
            assertThat(cell(more, A).paid()).isEqualTo(16);
            Result less = withPaid(phase, phase, 1, 2);
            assertThat(less.renewals()).isEqualTo(5);
            assertThat(less.fresh()).isEqualTo(6);
        }
    }

    @Test
    void afterARoundCloses_exactlyWhatIsPaid() {
        Result r = withPaid(Phase.CLOSED, Phase.OPEN, 1, 2);
        assertThat(r.renewals()).isEqualTo(1);
        assertThat(r.fresh()).isEqualTo(6);
        assertThat(withPaid(Phase.CLOSED, Phase.CLOSED, 1, 9).residents()).isEqualTo(10);
    }

    @Test
    void totalOnly_paidOfBothRoundsTogether_exactOnlyWhenBothClosed() {
        List<PastTerm> one = List.of(term(FALL, 2026, A, 20, 10, null));
        Paid open = new Paid(Phase.CLOSED, Phase.OPEN, Map.of(A, 1), Map.of(A, 2));
        assertThat(Forecaster.forecast(SPRING, 2027, one, Map.of(A, 20), open).residents()).isEqualTo(10);
        Paid closed = new Paid(Phase.CLOSED, Phase.CLOSED, Map.of(A, 1), Map.of(A, 2));
        assertThat(Forecaster.forecast(SPRING, 2027, one, Map.of(A, 20), closed).residents()).isEqualTo(3);
        Paid many = new Paid(Phase.OPEN, Phase.BEFORE, Map.of(A, 8), Map.of(A, 7));
        assertThat(Forecaster.forecast(SPRING, 2027, one, Map.of(A, 20), many).residents()).isEqualTo(15);
    }

    @Test
    void paidCellsSplitOnTheirOwn() {
        // Forecast puts all 6 new students in A; B already has 3 paid.
        Paid paid = new Paid(Phase.BEFORE, Phase.OPEN, Map.of(), Map.of(B, 3));
        Result r = Forecaster.forecast(SPRING, 2027, TWO, Map.of(A, 20, B, 20), paid);
        assertThat(cell(r, B).residents()).isEqualTo(3);
        assertThat(cell(r, B).paid()).isEqualTo(3);
        assertThat(r.fresh()).isEqualTo(9);
    }

    // ---- self-check ----

    private static List<PastTerm> six() {
        return new ArrayList<>(List.of(
                term(SPRING, 2025, A, 40, 20, null),
                term(SUMMER, 2025, A, 40, 12, 9),
                term(FALL, 2025, A, 40, 24, 8),
                term(SPRING, 2026, A, 40, 26, 17),
                term(SUMMER, 2026, A, 40, 16, 12),
                term(FALL, 2026, A, 40, 30, null)));
    }

    @Test
    void check_eachTermFromTheTermsBeforeIt() {
        List<Check> checks = Forecaster.check(six());
        assertThat(checks).extracting(Check::term)
                .containsExactly("Summer2025", "Fall2025", "Spring2026", "Summer2026", "Fall2026");
        // Summer2025 from Spring2025 alone: 20 of 40.
        assertThat(checks.get(0)).isEqualTo(new Check("Summer2025", 50.0, 30.0, 20.0));
    }

    @Test
    void check_neverSeesTheTermItGrades_norLaterOnes() {
        List<Check> before = Forecaster.check(six());
        List<PastTerm> changed = six();
        changed.set(3, term(SPRING, 2026, A, 40, 40, 40));        // Spring2026 itself
        changed.set(5, term(FALL, 2026, A, 40, 2, 1));            // and a later term
        List<Check> after = Forecaster.check(changed);
        assertThat(after.get(2).predicted()).isEqualTo(before.get(2).predicted());
        assertThat(after.get(2).actual()).isEqualTo(100.0);
        assertThat(after.subList(0, 2)).isEqualTo(before.subList(0, 2));
    }

    @Test
    void check_skipsTermsWithoutBeds() {
        List<PastTerm> history = Arrays.asList(term(SUMMER, 2026, A, 20, 8, 2), term(FALL, 2026, A, 0, 0, null));
        assertThat(Forecaster.check(history)).isEmpty();
    }
}
