package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lát 25 spec §4.3, BR-UT-05: below CREDIT_MIN_TO_REGISTER no new application or renewal; earlier ones go on. */
class CreditGateIT extends RegistrationTestBase {

    @Autowired RegistrationService registration;

    long r4;
    long room;
    long staffId;

    @BeforeEach
    void rooms() {
        r4 = roomType("R4", 4);
        room = room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, 2_500_000);
        staffId = jdbc.sql("INSERT INTO users (email, roles, enabled) VALUES ('gate@fpt.edu.vn', ARRAY['DORM_MANAGER'], TRUE) RETURNING id")
                .query(Long.class).single();
    }

    @AfterEach
    void resetCredit() {
        jdbc.sql("TRUNCATE credit_violations").update();
        jdbc.sql("DELETE FROM users WHERE email = 'gate@fpt.edu.vn'").update();
        jdbc.sql("UPDATE system_settings SET value = ? WHERE key = ?")
                .params(SettingKey.CREDIT_MIN_TO_REGISTER.defaultValue(), SettingKey.CREDIT_MIN_TO_REGISTER.name()).update();
    }

    void violation(long studentId, int points, boolean cancelled) {
        jdbc.sql("""
                        INSERT INTO credit_violations (student_id, occurred_on, content, points, recorded_by, recorded_at,
                            cancelled_by, cancelled_at, cancel_reason)
                        VALUES (?, DATE '2026-12-01', 'Vi phạm nội quy ký túc xá', ?, ?, now(), ?, ?, ?)""")
                .params(studentId, points, staffId, cancelled ? staffId : null, cancelled ? ts(NOW) : null,
                        cancelled ? "Ghi nhầm sinh viên khác" : null)
                .update();
    }

    long applications() {
        return jdbc.sql("SELECT count(*) FROM room_applications").query(Long.class).single();
    }

    @Test
    void newApplication_scoreBelowMin_422() throws Exception {
        long s = student("SE180001", Gender.MALE);
        violation(s, 30, false);
        violation(s, 25, false);
        long before = adminRemaining(spring, r4, Gender.MALE);
        applyNew(token(s), r4).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CREDIT_TOO_LOW"))
                .andExpect(jsonPath("$.message").value("Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX"));
        assertThat(applications()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM invoices").query(Long.class).single()).isZero();
        assertThat(adminRemaining(spring, r4, Gender.MALE)).isEqualTo(before);
    }

    @Test
    void renewal_scoreBelowMin_422() throws Exception {
        long s = student("SE180001", Gender.MALE);
        booking(s, bed(room, "B2"), fall, "CHECKED_IN");
        violation(s, 60, false);
        inRenewalWindow();
        call(token(s), "POST", "/me/applications", "{\"type\":\"RENEWAL\"}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CREDIT_TOO_LOW"))
                .andExpect(jsonPath("$.message").value("Điểm uy tín của bạn là 40, dưới mức tối thiểu 50 để đăng ký ở KTX"));
        assertThat(applications()).isZero();
    }

    // R5: TC-010
    @Test
    void scoreEqualMin_allowed() throws Exception {
        long equal = student("SE180001", Gender.MALE);
        violation(equal, 50, false);
        applyNew(token(equal), r4).andExpect(status().isCreated());
        long below = student("SE180002", Gender.MALE);
        violation(below, 51, false);
        applyNew(token(below), r4).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Điểm uy tín của bạn là 49, dưới mức tối thiểu 50 để đăng ký ở KTX"));
    }

    @Test
    void cancelledViolations_notCounted() throws Exception {
        long s = student("SE180001", Gender.MALE);
        violation(s, 60, true);
        applyNew(token(s), r4).andExpect(status().isCreated());
    }

    @Test
    void minZero_onlyNegativeBlocked() throws Exception {
        jdbc.sql("UPDATE system_settings SET value = '0' WHERE key = 'CREDIT_MIN_TO_REGISTER'").update();
        long zero = student("SE180001", Gender.MALE);
        violation(zero, 100, false);
        applyNew(token(zero), r4).andExpect(status().isCreated());
        long negative = student("SE180002", Gender.MALE);
        violation(negative, 100, false);
        violation(negative, 20, false);
        applyNew(token(negative), r4).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Điểm uy tín của bạn là -20, dưới mức tối thiểu 0 để đăng ký ở KTX"));
    }

    @Test
    void notEligible_reportedFirst() throws Exception {
        long s = student("SE180001", Gender.MALE, "RESERVED");
        violation(s, 55, false);
        applyNew(token(s), r4).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOT_ELIGIBLE"));
    }

    @Test
    void existingApplication_unaffected() throws Exception {
        long s = student("SE180001", Gender.MALE);
        String t = token(s);
        long app = id(applyNew(t, r4).andExpect(status().isCreated()));
        violation(s, 60, false);
        registration.markPaid(app);
        call(t, "GET", "/me/registration", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.current.id").value(app))
                .andExpect(jsonPath("$.current.status").value("PAID_WAITING_ALLOCATION"))
                .andExpect(jsonPath("$.creditScore").value(40));
    }

    @Test
    void registrationView_carriesScore() throws Exception {
        long s = student("SE180001", Gender.MALE);
        violation(s, 30, false);
        violation(s, 25, false);
        String body = call(token(s), "GET", "/me/registration", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.creditScore").value(45))
                .andExpect(jsonPath("$.creditMinToRegister").value(50))
                .andExpect(jsonPath("$.eligible").value(true))
                .andReturn().getResponse().getContentAsString();
        // App 1.2.1 reads these: still there, same names.
        for (String field : List.of("now", "term", "phase", "phaseClosesAt", "nextOpensAt", "eligible", "renewal",
                "roomTypes", "current", "surveyDone")) {
            assertThat(body).contains("\"" + field + "\":");
        }
    }
}
