package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec tests 3, 4, 5, 10, 12 (student side) and 13 (every remaining() also checks the manager's table). */
class ApplicationIT extends RegistrationTestBase {

    @Autowired RegistrationService registration;

    long r2;

    void twoBedsEachGender() {
        r2 = roomType("R2", 2);
        room(buildingA, r2, "101", Gender.MALE);
        room(buildingA, r2, "201", Gender.FEMALE);
        price(spring, r2, 1_500_000);
    }

    // R5: TC-017, TC-153
    @Test
    void newApplication_holdsSlot_untilHoldHours() throws Exception {
        twoBedsEachGender();
        String an = token(student("SE180001", Gender.MALE));
        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(2);

        applyNew(an, r2).andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("NEW"))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.roomTypeCode").value("R2"))
                .andExpect(jsonPath("$.price").value(1_500_000))
                .andExpect(jsonPath("$.holdExpiresAt").value(org.hamcrest.Matchers.startsWith("2026-12-10T03:00")));

        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(1);
        call(an, "GET", "/me/registration", null)
                .andExpect(jsonPath("$.phase").value("REGISTRATION"))
                .andExpect(jsonPath("$.term.code").value("SPRING_2027"))
                .andExpect(jsonPath("$.current.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.renewal").doesNotExist());
        applyNew(an, r2).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_APPLIED"));
    }

    // R5: TC-018
    @Test
    void maleAndFemaleQuotas_areSeparate() throws Exception {
        twoBedsEachGender();
        applyNew(token(student("SE180001", Gender.MALE)), r2).andExpect(status().isCreated());
        applyNew(token(student("SE180003", Gender.MALE)), r2).andExpect(status().isCreated());
        String third = token(student("SE180005", Gender.MALE));
        String chi = token(student("SE180002", Gender.FEMALE));

        applyNew(third, r2).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTA_EXHAUSTED"));
        assertThat(remaining(third, r2, Gender.MALE)).isZero();
        assertThat(remaining(chi, r2, Gender.FEMALE)).isEqualTo(2);
        applyNew(chi, r2).andExpect(status().isCreated());
        assertThat(remaining(chi, r2, Gender.FEMALE)).isEqualTo(1);
    }

    @Test
    void expiredHold_stopsCounting_andIsExpiredWhenSameStudentApplies() throws Exception {
        twoBedsEachGender();
        long anId = student("SE180001", Gender.MALE);
        String an = token(anId);
        long first = id(applyNew(an, r2).andExpect(status().isCreated()));
        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(1);

        clock.set(NOW.plus(Duration.ofHours(24)));
        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(2);
        call(an, "GET", "/me/applications", null).andExpect(jsonPath("$[0].status").value("EXPIRED"));

        long second = id(applyNew(an, r2).andExpect(status().isCreated()));
        assertThat(second).isNotEqualTo(first);
        assertThat(jdbc.sql("SELECT status FROM room_applications WHERE id = ?").param(first).query(String.class).single())
                .isEqualTo("EXPIRED");
        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(1);
    }

    // R5: TC-020
    @Test
    void windowsAndConditions() throws Exception {
        twoBedsEachGender();
        long r4 = roomType("R4", 4);
        room(buildingA, r4, "102", Gender.MALE); // no price in SPRING_2027
        long r6 = roomType("R6", 6);
        room(buildingA, r6, "103", Gender.MALE);
        price(spring, r6, 1_000_000);
        jdbc.sql("UPDATE room_types SET active = FALSE WHERE id = ?").param(r6).update();
        String an = token(student("SE180001", Gender.MALE));

        applyNew(an, r4).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("ROOM_TYPE_UNAVAILABLE"));
        applyNew(an, r6).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("ROOM_TYPE_UNAVAILABLE"));
        applyNew(token(student("SE180007", Gender.MALE, "RESERVED")), r2)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_ELIGIBLE"));

        clock.set(NOW.plus(Duration.ofDays(6)));
        applyNew(an, r2).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("OUTSIDE_WINDOW"));
        call(an, "GET", "/me/registration", null).andExpect(jsonPath("$.phase").value("CLOSED"));

        clock.set(NOW);
        long draft = term("SUMMER", 2027, "DRAFT", LocalDate.parse("2027-05-10"), LocalDate.parse("2027-08-10"),
                null, null, null, null);
        call(an, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"termId":%d}""".formatted(r2, draft))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TERM_NOT_OPEN"));
        jdbc.sql("UPDATE academic_terms SET status = 'DRAFT' WHERE id = ?").param(spring).update();
        applyNew(an, r2).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TERM_NOT_OPEN"));
        call(an, "GET", "/me/registration", null).andExpect(jsonPath("$.term").doesNotExist());
    }

    // R5: TC-162
    @Test
    void studentCancelsPending_slotReturns_butCannotCancelPaid() throws Exception {
        twoBedsEachGender();
        String an = token(student("SE180001", Gender.MALE));
        long app = id(applyNew(an, r2));

        call(an, "POST", "/me/applications/" + app + "/cancel", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(2);

        long again = id(applyNew(an, r2).andExpect(status().isCreated()));
        registration.markPaid(again);
        call(an, "POST", "/me/applications/" + again + "/cancel", null)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("CANNOT_CANCEL"));
    }

    // R5: TC-021
    @Test
    void cancellingSomeoneElsesApplication_is404() throws Exception {
        twoBedsEachGender();
        String an = token(student("SE180001", Gender.MALE));
        String binh = token(student("SE180003", Gender.MALE));
        long app = id(applyNew(binh, r2));

        call(an, "POST", "/me/applications/" + app + "/cancel", null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        call(an, "GET", "/me/applications", null).andExpect(jsonPath("$.length()").value(0));
    }
}
