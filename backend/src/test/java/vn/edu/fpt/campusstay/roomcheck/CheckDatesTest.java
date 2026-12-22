package vn.edu.fpt.campusstay.roomcheck;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.roomcheck.CheckDates.TermDates;
import vn.edu.fpt.campusstay.roomcheck.CheckViews.Repeat;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** When a schedule opens next (spec 2026-12-23-kiem-tra-phong §4.2 rule 3). */
class CheckDatesTest {

    static final TermDates FALL = term("2026-09-07", "2026-12-31");
    static final TermDates SPRING = term("2027-01-04", "2027-04-30");

    static TermDates term(String start, String end) {
        return new TermDates(LocalDate.parse(start), LocalDate.parse(end));
    }

    static String next(Repeat repeat, String first, String after, TermDates... terms) {
        return CheckDates.next(repeat, LocalDate.parse(first), LocalDate.parse(after), List.of(terms)).map(LocalDate::toString).orElse(null);
    }

    @Test
    void onceNeverAgain() {
        assertThat(next(Repeat.ONCE, "2026-12-01", "2026-12-01")).isNull();
    }

    @Test
    void weekly_skipsTheMissedOnes() {
        assertThat(next(Repeat.WEEKLY, "2026-12-01", "2026-12-01")).isEqualTo("2026-12-08");
        assertThat(next(Repeat.WEEKLY, "2026-12-01", "2026-12-25")).isEqualTo("2026-12-29");
    }

    @Test
    void monthly_fromTheFirstDate_soThe31stComesBack() {
        assertThat(next(Repeat.MONTHLY, "2027-01-31", "2027-01-31")).isEqualTo("2027-02-28");
        assertThat(next(Repeat.MONTHLY, "2027-01-31", "2027-02-28")).isEqualTo("2027-03-31");
        assertThat(next(Repeat.MONTHLY, "2026-12-15", "2026-12-15")).isEqualTo("2027-01-15");
        assertThat(next(Repeat.MONTHLY, "2026-12-15", "2027-05-20")).isEqualTo("2027-06-15");
    }

    @Test
    void termly_sameDistanceFromTheStart() {
        assertThat(next(Repeat.TERMLY, "2026-09-30", "2026-09-30", SPRING, FALL)).isEqualTo("2027-01-27");
        assertThat(next(Repeat.TERMLY, "2026-09-30", "2026-09-30", FALL)).isNull();
    }

    @Test
    void termly_neverPastTheTermsEnd() {
        assertThat(next(Repeat.TERMLY, "2026-12-30", "2026-12-30", FALL, term("2027-01-04", "2027-02-10"))).isEqualTo("2027-02-10");
    }

    @Test
    void termly_firstDateOutsideEveryTerm() {
        assertThat(next(Repeat.TERMLY, "2027-01-02", "2027-01-02", FALL, SPRING)).isNull();
    }
}
