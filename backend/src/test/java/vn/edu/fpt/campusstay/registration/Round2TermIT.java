package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec đợt 2 §4.1: SPRING_2027 is 2027-01-04..2027-04-30, its first round closes 2026-12-14T03:00Z; now is 2026-12-09. */
class Round2TermIT extends RegistrationTestBase {

    static final String OPEN = "2027-01-06T01:00:00Z";
    static final String CLOSE = "2027-01-20T10:00:00Z";
    static final String MOVE_IN = "2027-01-25";

    long type;

    @BeforeEach
    void setUp() {
        type = roomType("R4", 4);
    }

    ResultActions set(long term, String open, String close, String moveIn) throws Exception {
        return call(manager, "PUT", "/admin/terms/" + term + "/round2", """
                {"openAt":"%s","closeAt":"%s","moveInOn":"%s"}""".formatted(open, close, moveIn));
    }

    void termStatus(long term, String status) {
        jdbc.sql("UPDATE academic_terms SET status = ? WHERE id = ?").params(status, term).update();
    }

    long round2Application(String status) {
        long app = application(student("SE180001", Gender.MALE), spring, type, null, status);
        jdbc.sql("UPDATE room_applications SET move_in_on = ? WHERE id = ?").params(LocalDate.parse(MOVE_IN), app).update();
        return app;
    }

    ResultActions editTerm(String end, String registrationClose) throws Exception {
        return call(manager, "PUT", "/admin/terms/" + spring, """
                {"season":"SPRING","year":2027,"startDate":"2027-01-04","endDate":"%s",
                 "renewalOpenAt":"2026-11-29T03:00:00Z","renewalCloseAt":"2026-12-04T03:00:00Z",
                 "registrationOpenAt":"2026-12-04T03:00:00Z","registrationCloseAt":"%s"}""".formatted(end, registrationClose));
    }

    @ParameterizedTest
    @CsvSource({"OPEN,200", "ACTIVE,200", "DRAFT,422", "CLOSED,422"})
    void setsRound2_onOpenAndActiveTerm(String termStatus, int expected) throws Exception {
        termStatus(spring, termStatus);
        ResultActions r = set(spring, OPEN, CLOSE, MOVE_IN).andExpect(status().is(expected));
        if (expected == 200) {
            r.andExpect(jsonPath("$.round2OpenAt").value(OPEN)).andExpect(jsonPath("$.round2CloseAt").value(CLOSE))
                    .andExpect(jsonPath("$.round2MoveInOn").value(MOVE_IN));
        } else {
            r.andExpect(jsonPath("$.code").value("TERM_NOT_OPEN"));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-14T02:59:59Z, 2027-01-20T10:00:00Z, 2027-01-25, 422", // before the first round closes
            "2027-01-20T10:00:00Z, 2027-01-20T10:00:00Z, 2027-01-25, 422",
            "2027-01-06T01:00:00Z, 2027-01-24T17:00:01Z, 2027-01-25, 422", // after 00:00 (VN) of the move-in day
            "2026-12-15T01:00:00Z, 2026-12-20T10:00:00Z, 2027-01-03, 422",
            "2027-01-06T01:00:00Z, 2027-01-20T10:00:00Z, 2027-04-30, 422",
            "2027-01-06T01:00:00Z, 2027-01-24T17:00:00Z, 2027-01-25, 200",
            "2026-12-14T03:00:00Z, 2027-01-03T17:00:00Z, 2027-01-04, 200",
    })
    void checksTheOrder(String open, String close, String moveIn, int expected) throws Exception {
        ResultActions r = set(spring, open, close, moveIn).andExpect(status().is(expected));
        if (expected == 422) {
            r.andExpect(jsonPath("$.code").value("INVALID_DATES"));
        }
    }

    @Test
    void closingInThePast_isRefused() throws Exception {
        termStatus(spring, "ACTIVE");
        clock.set(java.time.Instant.parse("2027-01-21T00:00:00Z"));
        set(spring, OPEN, CLOSE, MOVE_IN).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
    }

    @ParameterizedTest
    @CsvSource({"PENDING_PAYMENT", "EXPIRED"})
    void withApplications_onlyCloseCanChange(String applicationStatus) throws Exception {
        set(spring, OPEN, CLOSE, MOVE_IN).andExpect(status().isOk());
        round2Application(applicationStatus);
        set(spring, OPEN, CLOSE, "2027-01-26").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROUND2_HAS_APPLICATIONS"));
        set(spring, "2027-01-07T01:00:00Z", CLOSE, MOVE_IN).andExpect(status().isConflict());
        call(manager, "DELETE", "/admin/terms/" + spring + "/round2", null).andExpect(status().isConflict());
        set(spring, OPEN, "2027-01-22T10:00:00Z", MOVE_IN).andExpect(status().isOk())
                .andExpect(jsonPath("$.round2CloseAt").value("2027-01-22T10:00:00Z"));
    }

    @Test
    void clears_whenNobodyApplied() throws Exception {
        set(spring, OPEN, CLOSE, MOVE_IN).andExpect(status().isOk());
        call(manager, "DELETE", "/admin/terms/" + spring + "/round2", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.round2MoveInOn").isEmpty());
    }

    @Test
    void editingAnOpenTerm_keepsRound2Consistent() throws Exception {
        set(spring, OPEN, CLOSE, MOVE_IN).andExpect(status().isOk());
        editTerm("2027-01-25", "2026-12-14T03:00:00Z").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
        call(manager, "PUT", "/admin/terms/" + spring + "/round2", """
                {"openAt":"2026-12-20T01:00:00Z","closeAt":"%s","moveInOn":"%s"}""".formatted(CLOSE, MOVE_IN)).andExpect(status().isOk());
        editTerm("2027-04-30", "2026-12-20T01:00:01Z").andExpect(status().isUnprocessableContent());
        editTerm("2027-04-29", "2026-12-14T03:00:00Z").andExpect(status().isOk())
                .andExpect(jsonPath("$.round2MoveInOn").value(MOVE_IN));
    }

    /** The price paid counts the days from the move-in day: other term dates would refund more than was paid. */
    @Test
    void withApplications_termDatesAreFixed() throws Exception {
        set(spring, OPEN, CLOSE, MOVE_IN).andExpect(status().isOk());
        round2Application("PAID_WAITING_ALLOCATION");
        editTerm("2027-05-07", "2026-12-20T10:00:00Z").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROUND2_HAS_APPLICATIONS"));
        editTerm("2027-04-30", "2026-12-20T10:00:00Z").andExpect(status().isOk());
    }

    @Test
    void activeTerm_oldMarksStayLocked() throws Exception {
        termStatus(spring, "ACTIVE");
        editTerm("2027-04-29", "2026-12-14T03:00:00Z").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERM_NOT_EDITABLE"));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"DORM_STAFF", "SUPER_ADMIN"})
    void onlyManager(Role role) throws Exception {
        call(bearer(role), "PUT", "/admin/terms/" + spring + "/round2", """
                {"openAt":"%s","closeAt":"%s","moveInOn":"%s"}""".formatted(OPEN, CLOSE, MOVE_IN)).andExpect(status().isForbidden());
        call(bearer(role), "DELETE", "/admin/terms/" + spring + "/round2", null).andExpect(status().isForbidden());
    }

    @Test
    void audited() throws Exception {
        long before = jdbc.sql("SELECT coalesce(max(id), 0) FROM audit_log").query(Long.class).single();
        set(spring, OPEN, CLOSE, MOVE_IN).andExpect(status().isOk());
        call(manager, "DELETE", "/admin/terms/" + spring + "/round2", null).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE id > ? ORDER BY id").param(before).query(String.class).list())
                .containsExactly("TERM_ROUND2_SET", "TERM_ROUND2_CLEAR");
    }
}
