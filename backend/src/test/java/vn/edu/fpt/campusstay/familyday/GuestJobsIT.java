package vn.edu.fpt.campusstay.familyday;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The one reminder (spec 5.4) and the end of the names (5.6). */
class GuestJobsIT extends FamilyDayTestBase {

    @Autowired GuestOverdueJob overdue;
    @Autowired GuestPurgeJob purge;
    @Autowired TransactionTemplate tx;

    /** As the runner does: one transaction per daily job. */
    private List<String> purged(LocalDate day) {
        return tx.execute(s -> purge.run(day));
    }

    @Test
    void remindsOnce_15MinutesAfter_onlyWhoseGuestsAreInside() throws Exception {
        long id = published();
        long a = living("SE180001", roomA);
        long gone = living("SE180002", roomA);
        register(a, id, slot(id, 0), guest("Trần Thị Hoa", 1975), guest("Bố", 1970));
        register(gone, id, slot(id, 0), guest("Cô", 1980));
        clock.set(NINE);
        for (long g : guestIds(a)) {
            desk(g, "check-in").andExpect(status().isOk());
        }
        long aunt = guestIds(gone).getFirst();
        desk(aunt, "check-in");
        desk(aunt, "check-out");

        assertThat(overdue.run(ELEVEN.plus(Duration.ofMinutes(15)).minusSeconds(1))).isEmpty();
        assertThat(overdue.run(ELEVEN.plus(Duration.ofMinutes(15)))).isPresent();
        assertThat(overdue.run(ELEVEN.plus(Duration.ofMinutes(20)))).isEmpty();
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ?").param(a).query(String.class).single())
                .contains("2 người", "11:00").doesNotContain("Hoa");
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ?", gone)).isZero();
    }

    @Test
    void namesGo_90DaysAfterTheDay_figuresStay() throws Exception {
        long id = published();
        long a = living("SE180001", roomA);
        register(a, id, slot(id, 0), guest("Trần Thị Hoa", 1975));
        clock.set(NINE);
        desk(guestIds(a).getFirst(), "check-in");
        desk(guestIds(a).getFirst(), "check-out");
        LocalDate due = LocalDate.parse("2026-12-12").plusDays(90);

        assertThat(purged(due.minusDays(1))).isEmpty();
        assertThat(count("SELECT count(*) FROM family_day_guests WHERE full_name IS NOT NULL")).isEqualTo(1);
        assertThat(purged(due)).hasSize(1);
        assertThat(purged(due)).isEmpty();
        assertThat(count("SELECT count(*) FROM family_day_guests WHERE full_name IS NULL AND relationship IS NULL AND birth_year IS NULL "
                + "AND checked_out_at IS NOT NULL")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'GUEST_PURGE'")).isEqualTo(1);
        call(manager, "GET", ADMIN + "/" + id, null).andExpect(jsonPath("$.slots[0].arrived").value(1));
        call(staff, "GET", ADMIN + "/" + id + "/guests", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].fullName").doesNotExist());
    }

    @Test
    void keepDaysIsASetting_andCancelledOnesGoToo() throws Exception {
        long id = published();
        long a = living("SE180001", roomA);
        register(a, id, slot(id, 0), guest("Mẹ", 1975));
        call(token(a), "DELETE", ME + "/" + id + "/registration", null).andExpect(status().isOk());
        setting(SettingKey.GUEST_KEEP_DAYS, "30");
        assertThat(purged(LocalDate.parse("2027-01-11"))).hasSize(1);
        assertThat(count("SELECT count(*) FROM family_day_guests WHERE full_name IS NOT NULL")).isZero();
    }
}
