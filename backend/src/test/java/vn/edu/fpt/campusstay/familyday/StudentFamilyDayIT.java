package vn.edu.fpt.campusstay.familyday;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who sees a day, registering and cancelling (spec 5.2). */
class StudentFamilyDayIT extends FamilyDayTestBase {

    private static final String MUM = guest("Trần Thị Hoa", 1975);

    private void sees(long student, int days) throws Exception {
        call(token(student), "GET", ME, null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(days)));
    }

    @Test
    void onlyResidentsOfTheBuildings_seeAndRegister() throws Exception {
        long id = published();
        long here = living("SE180001", roomA);
        long overstay = living("SE180002", roomA);
        jdbc.sql("UPDATE bookings SET status = 'OVERSTAY' WHERE student_id = ?").param(overstay).update();
        long elsewhere = living("SE180003", roomB);
        long notYetIn = living("SE180004", roomA);
        jdbc.sql("UPDATE bookings SET status = 'ASSIGNED' WHERE student_id = ?").param(notYetIn).update();
        long homeless = student("SE180005", Gender.MALE);

        sees(here, 1);
        sees(overstay, 1);
        for (long s : new long[]{elsewhere, notYetIn, homeless}) {
            sees(s, 0);
            register(s, id, slot(id, 0), MUM).andExpect(status().isNotFound());
        }
        call(token(here), "GET", ME, null).andExpect(jsonPath("$[0].canRegister").value(true))
                .andExpect(jsonPath("$[0].registration").doesNotExist()).andExpect(jsonPath("$[0].slots[0].remaining").value(3));
    }

    @Test
    void registers_thenCancels_andThePlacesComeBack() throws Exception {
        long id = published();
        long s = living("SE180001", roomA);
        register(s, id, slot(id, 0), guest("  Trần Thị Hoa ", 1975), guest("Em Bé", 2020)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.canRegister").value(false))
                .andExpect(jsonPath("$.slots[0].remaining").value(1))
                .andExpect(jsonPath("$.registration.slotId").value(slot(id, 0)))
                .andExpect(jsonPath("$.registration.canCancel").value(true))
                .andExpect(jsonPath("$.registration.guests", hasSize(2)))
                .andExpect(jsonPath("$.registration.guests[0].fullName").value("Trần Thị Hoa"))
                .andExpect(jsonPath("$.registration.guests[0].status").value("NOT_ARRIVED"));
        register(s, id, slot(id, 1), MUM).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_REGISTERED"));

        call(token(s), "DELETE", ME + "/" + id + "/registration", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.registration").doesNotExist()).andExpect(jsonPath("$.slots[0].remaining").value(3))
                .andExpect(jsonPath("$.canRegister").value(true));
        call(token(s), "DELETE", ME + "/" + id + "/registration", null).andExpect(status().isNotFound());
        register(s, id, slot(id, 1), MUM).andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM audit_log WHERE action IN ('FAMILY_DAY_REGISTER', 'FAMILY_DAY_UNREGISTER')")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM audit_log WHERE audit_log::text LIKE '%Hoa%'")).isZero();
    }

    @Test
    void guestsAreChecked() throws Exception {
        long id = published();
        long s = living("SE180001", roomA);
        long slot = slot(id, 0);
        register(s, id, slot, guest("Em", 2009)).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("ADULT_REQUIRED"));
        register(s, id, slot, MUM, MUM, MUM).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TOO_MANY_GUESTS"));
        register(s, id, slot, MUM, guest("Em", 2027)).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("BIRTH_YEAR_INVALID"));
        register(s, id, slot).andExpect(status().isBadRequest());
        register(s, id, slot, guest(" ", 1975)).andExpect(status().isBadRequest());
        register(s, id, 99999, MUM).andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM family_day_registrations")).isZero();
        register(s, id, slot, guest("Anh", 2008)).andExpect(status().isCreated()); // 18 by the year
    }

    @Test
    void aFullSlot_saysHowManyPlacesAreLeft() throws Exception {
        long id = published();
        register(living("SE180001", roomA), id, slot(id, 0), MUM, MUM).andExpect(status().isCreated());
        long s = living("SE180002", roomA);
        register(s, id, slot(id, 0), MUM, MUM).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SLOT_FULL"))
                .andExpect(jsonPath("$.details.remaining").value(1));
        register(s, id, slot(id, 0), MUM).andExpect(status().isCreated());
    }

    @Test
    void deadlines() throws Exception {
        long id = published();
        long s = living("SE180001", roomA);
        long late = living("SE180002", roomA);
        register(s, id, slot(id, 0), MUM).andExpect(status().isCreated());
        clock.set(Instant.parse("2026-12-11T10:00:00Z"));
        register(late, id, slot(id, 1), MUM).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REGISTRATION_CLOSED"));
        call(token(late), "GET", ME, null).andExpect(jsonPath("$[0].canRegister").value(false));
        // Cancelling stays possible until the slot starts.
        clock.set(NINE);
        call(token(s), "GET", ME, null).andExpect(jsonPath("$[0].registration.canCancel").value(false));
        call(token(s), "DELETE", ME + "/" + id + "/registration", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAMILY_DAY_STARTED"));
        clock.set(NINE.minusSeconds(1));
        call(token(s), "DELETE", ME + "/" + id + "/registration", null).andExpect(status().isOk());
    }

    @Test
    void cannotCancel_onceAGuestCameInEarly() throws Exception {
        long id = published();
        long s = living("SE180001", roomA);
        register(s, id, slot(id, 0), MUM);
        clock.set(NINE.minusSeconds(600));
        desk(guestIds(s).getFirst(), "check-in").andExpect(status().isOk());
        call(token(s), "DELETE", ME + "/" + id + "/registration", null).andExpect(status().isConflict());
    }

    @Test
    void pastDaysGo_unlessAGuestIsStillInside_andMoversKeepTheirs() throws Exception {
        long id = published();
        long s = living("SE180001", roomA);
        long idle = living("SE180002", roomA);
        register(s, id, slot(id, 0), MUM);
        jdbc.sql("UPDATE bookings SET bed_space_id = ? WHERE student_id = ?").params(bed(roomB, "B4"), s).update();
        sees(s, 1);
        clock.set(NINE);
        desk(guestIds(s).getFirst(), "check-in").andExpect(status().isOk());
        clock.set(Instant.parse("2026-12-12T17:00:00Z")); // 00:00 of the 13th in Vietnam
        sees(idle, 0);
        sees(s, 1);
        desk(guestIds(s).getFirst(), "check-out").andExpect(status().isOk());
        sees(s, 0);
    }

    @Test
    void aCancelledDay_isShownOnlyToTheRegistered() throws Exception {
        long id = published();
        long s = living("SE180001", roomA);
        long idle = living("SE180002", roomA);
        register(s, id, slot(id, 0), MUM);
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Trời mưa bão lớn\"}").andExpect(status().isOk());
        sees(idle, 0);
        call(token(s), "GET", ME, null).andExpect(jsonPath("$[0].cancelReason").value("Trời mưa bão lớn"))
                .andExpect(jsonPath("$[0].registration.canCancel").value(false));
        call(token(s), "DELETE", ME + "/" + id + "/registration", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAMILY_DAY_CANCELLED"));
    }

    @Test
    void theGuestsAreInOnesOwnFile_andGoWhenErased() throws Exception {
        long id = published();
        long s = living("SE180001", roomA);
        long other = living("SE180002", roomA);
        register(s, id, slot(id, 0), MUM);
        register(other, id, slot(id, 0), guest("Người Khác", 1970));
        assertThat(file(s)).contains("Đăng ký người thân", "Trần Thị Hoa").doesNotContain("Người Khác");

        jdbc.sql("DELETE FROM bookings WHERE student_id = ?").param(s).update();
        call(token(s), "POST", "/me/privacy/erasure", "{}").andExpect(status().isCreated());
        long request = jdbc.sql("SELECT id FROM erasure_requests").query(Long.class).single();
        call(manager, "POST", "/admin/erasure-requests/" + request + "/approve", "{}").andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM family_day_guests WHERE full_name IS NULL AND relationship IS NULL AND birth_year IS NULL")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM family_day_guests WHERE full_name = 'Người Khác'")).isEqualTo(1);
        // Nobody can cancel for a closed account: its place is free again.
        assertThat(count("SELECT count(*) FROM family_day_registrations WHERE cancelled_at IS NULL AND student_id = ?", s)).isZero();
        assertThat(count("SELECT count(*) FROM family_day_registrations WHERE cancelled_at IS NULL")).isEqualTo(1);
    }

    private String file(long student) throws Exception {
        return call(token(student), "GET", "/me/privacy/export", null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
