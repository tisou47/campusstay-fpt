package vn.edu.fpt.campusstay.familyday;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The front desk: the list, in, out, undo (spec 5.3). */
class GuestDeskIT extends FamilyDayTestBase {

    private long day;
    private long a;
    private long mum;

    @BeforeEach
    void registered() throws Exception {
        day = published();
        a = living("SE180001", roomA);
        register(a, day, slot(day, 0), guest("Trần Thị Hoa", 1975), guest("Trần 100%", 1970)).andExpect(status().isCreated());
        mum = guestIds(a).getFirst();
    }

    private ResultActions guests(String query) throws Exception {
        return call(staff, "GET", ADMIN + "/" + day + "/guests" + query, null).andExpect(status().isOk());
    }

    private static String q(String text) {
        return "?q=" + text;
    }

    private void refused(long guest, String action, String code) throws Exception {
        desk(guest, action).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void theListFinds_byGuest_student_slotAndStatus() throws Exception {
        long b = living("SE180002", roomA);
        register(b, day, slot(day, 1), guest("Lê Văn Bố", 1968));
        guests("").andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.items[0].studentCode").value("SE180001"))
                .andExpect(jsonPath("$.items[0].room").value("DOM_A-101")).andExpect(jsonPath("$.items[0].startsAt").value(NINE.toString()));
        guests(q("hoa")).andExpect(jsonPath("$.items[*].fullName", contains("Trần Thị Hoa")));
        guests(q("se180002")).andExpect(jsonPath("$.items[*].fullName", contains("Lê Văn Bố")));
        guests(q("Sinh viên SE180002")).andExpect(jsonPath("$.total").value(1));
        guests(q("%")).andExpect(jsonPath("$.items[*].fullName", contains("Trần 100%")));
        guests("?slotId=" + slot(day, 1)).andExpect(jsonPath("$.total").value(1));
        clock.set(NINE);
        desk(mum, "check-in").andExpect(status().isOk());
        guests("?q=&slotId=&status=&page=0&size=50").andExpect(jsonPath("$.total").value(3)); // how the web sends "no filter"
        guests("?status=INSIDE").andExpect(jsonPath("$.items[*].fullName", contains("Trần Thị Hoa")));
        guests("?status=NOT_ARRIVED").andExpect(jsonPath("$.total").value(2));
        clock.set(ELEVEN);
        guests("?status=OVERDUE").andExpect(jsonPath("$.total").value(1));
        guests("?status=INSIDE").andExpect(jsonPath("$.total").value(0));
        guests("?status=NO_SHOW").andExpect(jsonPath("$.total").value(1));
        guests("?page=1&size=2").andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.items.length()").value(1));
        call(token(b), "DELETE", ME + "/" + day + "/registration", null).andExpect(status().isOk());
        guests("").andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void inAndOut_onceEach_withThePaperChecked() throws Exception {
        clock.set(NINE);
        call(staff, "POST", "/admin/family-day-guests/" + mum + "/check-in", "{\"identityChecked\":false}").andExpect(status().isBadRequest());
        call(staff, "POST", "/admin/family-day-guests/" + mum + "/check-in", "{}").andExpect(status().isBadRequest());
        refused(mum, "check-out", "GUEST_STATE_CHANGED");
        desk(mum, "check-in").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INSIDE"))
                .andExpect(jsonPath("$.checkedInAt").value(NINE.toString())).andExpect(jsonPath("$.canCheckIn").value(false));
        refused(mum, "check-in", "GUEST_STATE_CHANGED");
        desk(mum, "check-out").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LEFT"));
        for (String action : new String[]{"check-in", "check-out", "undo-check-in"}) {
            refused(mum, action, "GUEST_STATE_CHANGED");
        }
        assertThat(count("SELECT count(*) FROM audit_log WHERE action IN ('GUEST_CHECK_IN', 'GUEST_CHECK_OUT')")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM audit_log WHERE audit_log::text LIKE '%Hoa%'")).isZero();
        desk(99999, "check-out").andExpect(status().isNotFound());
        desk(bearer(Role.SUPER_ADMIN), mum, "check-out").andExpect(status().isForbidden());
        desk(token(a), mum, "check-out").andExpect(status().isForbidden());
    }

    @Test
    void onlyFrom15MinutesBefore_untilTheSlotEnds() throws Exception {
        clock.set(NINE.minusSeconds(15 * 60 + 1));
        guests("").andExpect(jsonPath("$.items[0].canCheckIn").value(false));
        refused(mum, "check-in", "NOT_IN_SLOT_TIME");
        clock.set(ELEVEN);
        refused(mum, "check-in", "NOT_IN_SLOT_TIME");
        clock.set(ELEVEN.minusSeconds(1));
        desk(mum, "check-in").andExpect(status().isOk());
        desk(mum, "undo-check-in").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NOT_ARRIVED"))
                .andExpect(jsonPath("$.checkedInAt").doesNotExist());
        clock.set(NINE.minusSeconds(15 * 60));
        guests("").andExpect(jsonPath("$.items[0].canCheckIn").value(true));
        desk(mum, "check-in").andExpect(status().isOk());
    }

    @Test
    void anOverdueGuestLeaves_evenAfterMidnight() throws Exception {
        clock.set(NINE);
        desk(mum, "check-in").andExpect(status().isOk());
        clock.set(Instant.parse("2026-12-12T18:00:00Z"));
        guests("").andExpect(jsonPath("$.items[0].status").value("OVERDUE"));
        desk(mum, "check-out").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LEFT"));
    }

    @Test
    void aStudentWhoLeft_receivesNobody_oneStillCheckingOutDoes() throws Exception {
        clock.set(NINE);
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE student_id = ?").param(a).update();
        guests("").andExpect(jsonPath("$.items[0].canCheckIn").value(false)).andExpect(jsonPath("$.items[0].room").doesNotExist());
        refused(mum, "check-in", "STUDENT_LEFT");
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_PENDING' WHERE student_id = ?").param(a).update();
        desk(mum, "check-in").andExpect(status().isOk());
    }
}
