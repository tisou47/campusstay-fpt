package vn.edu.fpt.campusstay.forecast;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.forecast.PastTerm.Cell;
import vn.edu.fpt.campusstay.forecast.PastTerm.Figures;
import vn.edu.fpt.campusstay.inventory.Season;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Plan du-bao-ky-toi, Việc 1: what each past term had (decisions 1, 2, 9, 10, 13, 14). */
class TermHistoryIT extends ForecastTestBase {

    private static final LocalDate SPRING_START = LocalDate.parse("2027-01-04");

    @Autowired TermHistory history;

    private PastTerm only(String name) {
        return history.before(SPRING_START).stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void closedTerm_everyoneCheckedOut_stillHasItsResidents_andOnlyThoseWhoCheckedIn() {
        long summer = term("SUMMER", 2026, "CLOSED", "2026-05-11", "2026-08-20");
        long room = room(r4, "101", Gender.MALE);
        for (int i = 1; i <= 3; i++) {
            stay(student("SE10000" + i, Gender.MALE), bed(room, "B" + i), summer, "CHECKED_OUT", "2026-05-11");
        }
        stay(student("SE100004", Gender.MALE), bed(room, "B4"), summer, "NO_SHOW", null);
        stay(student("SE100005", Gender.MALE), bed(room, "B4"), summer, "CANCELLED", null);
        stay(student("SE100006", Gender.MALE), bed(room, "B4"), summer, "ASSIGNED", null);

        assertThat(only("SUMMER2026").cells().get(new Cell(r4, Gender.MALE)).residents()).isEqualTo(3);
    }

    @Test
    void roomChange_countsOnce_inTheLastRoomType() {
        long a = room(r4, "101", Gender.FEMALE);
        long b = room(r2, "102", Gender.FEMALE);
        long s = student("SE100001", Gender.FEMALE);
        stay(s, bed(a, "B1"), fall, "TRANSFERRED", "2026-09-07");
        stay(s, bed(b, "B1"), fall, "CHECKED_IN", "2026-10-01");

        Map<Cell, Figures> cells = only("FALL2026").cells();
        assertThat(cells.get(new Cell(r2, Gender.FEMALE)).residents()).isEqualTo(1);
        assertThat(cells.get(new Cell(r4, Gender.FEMALE)).residents()).isZero();
    }

    @Test
    void renewals_unknownWithoutApplications_otherwiseAllocatedRenewalsOfResidents() {
        long room = room(r4, "101", Gender.MALE);
        long s1 = student("SE100001", Gender.MALE);
        long s2 = student("SE100002", Gender.MALE);
        stay(s1, bed(room, "B1"), fall, "CHECKED_IN", "2026-09-07");
        stay(s2, bed(room, "B2"), fall, "CHECKED_IN", "2026-09-07");
        Cell cell = new Cell(r4, Gender.MALE);
        assertThat(only("FALL2026").cells().get(cell).renewals()).isNull();

        application(s1, fall, r4, Gender.MALE, "RENEWAL", "ALLOCATED", bed(room, "B1"));
        application(s2, fall, r4, Gender.MALE, "NEW", "ALLOCATED", null);
        application(student("SE100003", Gender.MALE), fall, r4, Gender.MALE, "RENEWAL", "ALLOCATED", bed(room, "B3"));
        assertThat(only("FALL2026").cells().get(cell)).isEqualTo(new Figures(4, 2, 1));
    }

    @Test
    void closingTheTerm_snapshotsBeds_laterBedsDoNotChangeHistory() throws Exception {
        room(r4, "101", Gender.MALE);
        // A retired room type that had a resident still gets its row.
        long old = roomType("R6", 6);
        long oldRoom = room(old, "201", Gender.FEMALE);
        stay(student("SE100001", Gender.FEMALE), bed(oldRoom, "B1"), fall, "CHECKED_OUT", "2026-09-07");
        jdbc.sql("UPDATE room_types SET active = FALSE WHERE id = ?").param(old).update();

        call(manager, "POST", "/admin/terms/" + fall + "/status", "{\"status\":\"CLOSED\"}").andExpect(status().isOk());
        room(r4, "102", Gender.MALE);
        history.snapshotBeds(fall); // a second run keeps the first

        PastTerm t = only("FALL2026");
        assertThat(t.bedsKnown()).isTrue();
        assertThat(t.cells().get(new Cell(r4, Gender.MALE)).beds()).isEqualTo(4);
        assertThat(t.cells().get(new Cell(old, Gender.FEMALE))).isEqualTo(new Figures(6, 1, null));
        assertThat(count("SELECT count(*) FROM term_beds WHERE term_id = ? AND room_type_id = ?", fall, r4)).isEqualTo(1);
    }

    @Test
    void closedBeforeSnapshots_usesTodaysBeds_andSaysSo() {
        jdbc.sql("UPDATE academic_terms SET status = 'CLOSED' WHERE id = ?").param(fall).update();
        room(r2, "101", Gender.MALE);

        PastTerm t = only("FALL2026");
        assertThat(t.bedsKnown()).isFalse();
        assertThat(t.cells().get(new Cell(r2, Gender.MALE)).beds()).isEqualTo(2);
    }

    @Test
    void latePercent_countsOnlyBillsDueOrPaid_notCancelled() {
        long s = student("SE100001", Gender.MALE);
        Instant past = NOW.minusSeconds(86_400 * 10);
        utilityInvoice(s, fall, "PAID", past, past.minusSeconds(60));      // on time
        utilityInvoice(s, fall, "PAID", past, past.plusSeconds(60));       // late
        utilityInvoice(s, fall, "UNPAID", past, null);                     // overdue
        utilityInvoice(s, fall, "PARTIALLY_PAID", past, null);             // overdue
        utilityInvoice(s, fall, "UNPAID", NOW.plusSeconds(86_400), null);  // not due yet
        utilityInvoice(s, fall, "CANCELLED", past, null);                  // cancelled
        assertThat(only("FALL2026").latePercent()).isEqualTo(75.0);
    }

    @Test
    void noUtilityBills_latePercentUnknown() {
        assertThat(only("FALL2026").latePercent()).isNull();
    }

    @Test
    void order_whichTermsAreIn_andHandEnteredOnesStepAsideForSystemTerms() {
        term("SUMMER", 2026, "CLOSED", "2026-05-11", "2026-08-20");
        term("FALL", 2027, "DRAFT", "2027-09-06", "2027-12-30");
        pastTerm("SPRING", 2026, "Sổ sách 2026", r4);
        pastTerm("SUMMER", 2026, "Trùng kỳ hệ thống", r4);

        List<PastTerm> terms = history.before(SPRING_START);
        assertThat(terms).extracting(PastTerm::name).containsExactly("Spring2026", "SUMMER2026", "FALL2026");
        PastTerm manual = terms.get(0);
        assertThat(manual.manual()).isTrue();
        assertThat(manual.season()).isEqualTo(Season.SPRING);
        assertThat(manual.source()).isEqualTo("Sổ sách 2026");
        assertThat(manual.latePercent()).isEqualTo(12.5);
        assertThat(manual.cells()).containsEntry(new Cell(r4, Gender.MALE), new Figures(8, 6, null));
        assertThat(terms.get(1).manual()).isFalse();
        // Terms that started on or after the date are not history.
        assertThat(history.before(LocalDate.parse("2026-09-07"))).extracting(PastTerm::name)
                .containsExactly("Spring2026", "SUMMER2026");
    }

    private void pastTerm(String season, int year, String source, long roomTypeId) {
        long id = jdbc.sql("INSERT INTO past_terms (season, year, late_percent, source) VALUES (?, ?, 12.5, ?) RETURNING id")
                .params(season, year, source).query(Long.class).single();
        jdbc.sql("INSERT INTO past_term_rooms (past_term_id, room_type_id, gender, beds, residents) VALUES (?, ?, 'MALE', 8, 6)")
                .params(id, roomTypeId).update();
    }
}
