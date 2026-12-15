package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec tests 6, 7, 8. */
class RenewalIT extends RegistrationTestBase {

    static final String RENEW = "{\"type\":\"RENEWAL\"}";

    @Autowired RegistrationService registration;

    long r4;
    long room;
    long anId;
    String an;
    long fallBooking;

    /** An lives in DOM_A-101 / B2 in FALL_2026; the clock is in SPRING_2027's renewal window. */
    void anLivesInB2() {
        r4 = roomType("R4", 4);
        room = room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, 2_500_000);
        anId = student("SE180001", Gender.MALE);
        an = token(anId);
        fallBooking = booking(anId, bed(room, "B2"), fall, "CHECKED_IN");
        inRenewalWindow();
    }

    @Test
    void renewal_keepsTheOldBed_markPaidCreatesBooking_quotaCountedOnce() throws Exception {
        anLivesInB2();
        call(an, "GET", "/me/registration", null)
                .andExpect(jsonPath("$.phase").value("RENEWAL"))
                .andExpect(jsonPath("$.renewal.eligible").value(true))
                .andExpect(jsonPath("$.renewal.bedLabel").value("DOM_A-101 / B2"))
                .andExpect(jsonPath("$.renewal.roomTypeId").value(r4));
        assertThat(remaining(an, r4, Gender.MALE)).isEqualTo(4);

        long app = id(call(an, "POST", "/me/applications", RENEW).andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("RENEWAL"))
                .andExpect(jsonPath("$.bedLabel").value("DOM_A-101 / B2")));
        assertThat(remaining(an, r4, Gender.MALE)).isEqualTo(3);

        registration.markPaid(app);

        Map<String, Object> booking = jdbc.sql("""
                        SELECT bed_space_id, status, previous_booking_id, application_id FROM bookings WHERE term_id = ?""")
                .param(spring).query().singleRow();
        assertThat(booking).containsEntry("bed_space_id", bed(room, "B2")).containsEntry("status", "ASSIGNED")
                .containsEntry("previous_booking_id", fallBooking).containsEntry("application_id", app);
        call(an, "GET", "/me/applications", null).andExpect(jsonPath("$[0].status").value("ALLOCATED"));
        assertThat(remaining(an, r4, Gender.MALE)).isEqualTo(3);
        assertThatThrownBy(() -> registration.markPaid(app)).isInstanceOf(BusinessException.class);
    }

    @Test
    void renewalApplication_cannotJoinAGroup() throws Exception {
        anLivesInB2();
        long app = id(call(an, "POST", "/me/applications", RENEW));
        call(an, "POST", "/me/applications/" + app + "/group", "{\"create\":true}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("GROUP_NOT_ALLOWED"));
    }

    // R5: TC-012
    @Test
    void bedInMaintenance_blocksRenewal_butSameTypeNewIsAllowedInRenewalWindow() throws Exception {
        anLivesInB2();
        long r6 = roomType("R6", 6);
        room(buildingA, r6, "102", Gender.MALE);
        price(spring, r6, 2_000_000);
        jdbc.sql("UPDATE bed_spaces SET status = 'MAINTENANCE' WHERE id = ?").param(bed(room, "B2")).update();

        call(an, "GET", "/me/registration", null)
                .andExpect(jsonPath("$.renewal.eligible").value(false))
                .andExpect(jsonPath("$.renewal.reason").isNotEmpty());
        call(an, "POST", "/me/applications", RENEW).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("RENEWAL_BED_UNAVAILABLE"))
                .andExpect(jsonPath("$.details.reason").isNotEmpty());
        applyNew(an, r6).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("OUTSIDE_WINDOW"));
        applyNew(an, r4).andExpect(status().isCreated()).andExpect(jsonPath("$.type").value("NEW"));
    }

    /** Slice 13 plan #25, #27 ({@code renewalBedTaken}): someone still checking out of the bed in that term holds it. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void bedHeldByACheckoutInProgress_blocksRenewal(String status) throws Exception {
        anLivesInB2();
        long other = booking(student("SE180009", Gender.MALE), bed(room, "B2"), spring, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(status, other).update();
        call(an, "GET", "/me/registration", null).andExpect(jsonPath("$.renewal.eligible").value(false));
        call(an, "POST", "/me/applications", RENEW).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("RENEWAL_BED_UNAVAILABLE"));
    }

    @Test
    void roomNowForTheOtherGender_blocksRenewal() throws Exception {
        anLivesInB2();
        jdbc.sql("UPDATE rooms SET gender = 'FEMALE' WHERE id = ?").param(room).update();
        call(an, "POST", "/me/applications", RENEW).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("RENEWAL_BED_UNAVAILABLE"));
    }

    // R5: TC-013
    @Test
    void noBookingInTheImmediatelyPreviousTerm_cannotRenew() throws Exception {
        r4 = roomType("R4", 4);
        room = room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, 2_500_000);
        long binhId = student("SE180003", Gender.MALE);
        // Lived in SPRING_2026, skipped the summer and FALL_2026: no renewal into SPRING_2027 (BA: no summer skip).
        long spring2026 = term("SPRING", 2026, "CLOSED", LocalDate.parse("2026-01-05"), LocalDate.parse("2026-04-30"),
                null, null, null, null);
        booking(binhId, bed(room, "B1"), spring2026, "CHECKED_OUT");
        String binh = token(binhId);
        inRenewalWindow();

        call(binh, "GET", "/me/registration", null).andExpect(jsonPath("$.renewal").doesNotExist());
        call(binh, "POST", "/me/applications", RENEW).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NO_PREVIOUS_BOOKING"));
        applyNew(binh, r4).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("OUTSIDE_WINDOW"));
    }

    // R5: TC-011
    @Test
    void renewalOutsideItsWindow_isRejected() throws Exception {
        anLivesInB2();
        clock.set(NOW);
        call(an, "POST", "/me/applications", RENEW).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OUTSIDE_WINDOW"));
    }

    @Test
    void paidNewApplication_waitsForAllocation_andKeepsItsSlotPastTheHold() throws Exception {
        long r2 = roomType("R2", 2);
        room(buildingA, r2, "101", Gender.MALE);
        price(spring, r2, 1_500_000);
        String binh = token(student("SE180003", Gender.MALE));
        long app = id(applyNew(binh, r2));

        registration.markPaid(app);

        call(binh, "GET", "/me/applications", null).andExpect(jsonPath("$[0].status").value("PAID_WAITING_ALLOCATION"));
        clock.set(NOW.plus(Duration.ofDays(2)));
        assertThat(remaining(binh, r2, Gender.MALE)).isEqualTo(1);
    }

    @Test
    void markPaid_afterHoldExpired_isRefused() throws Exception {
        long r2 = roomType("R2", 2);
        room(buildingA, r2, "101", Gender.MALE);
        price(spring, r2, 1_500_000);
        long app = id(applyNew(token(student("SE180003", Gender.MALE)), r2));
        clock.set(NOW.plus(Duration.ofDays(2)));

        assertThatThrownBy(() -> registration.markPaid(app)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).code()).isEqualTo("HOLD_EXPIRED");
    }
}
