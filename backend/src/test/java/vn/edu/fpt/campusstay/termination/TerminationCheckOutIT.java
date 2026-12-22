package vn.edu.fpt.campusstay.termination;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Whoever checks the student out, the reason is the decision's (spec 2026-12-22 cham-dut-giua-ky §4.2 rule 6). As
 * LeaveReasonIT: R2 at 4,200,000 for a term of 120 days, leaving on 2026-12-09 with 60 days left, 2,100,000 unused.
 */
class TerminationCheckOutIT extends OperationsTestBase {
    private long student;
    private long stay;

    @BeforeEach
    void living() {
        long term = term("SUMMER", 2026, "ACTIVE", "2026-10-10", "2027-02-07");
        price(term, r2, 4_200_000);
        student = student("SE180001", Gender.MALE);
        stay = booking(student, bed(room(r2, "201", Gender.MALE), "B1"), term, "CHECKED_IN");
    }

    private void decide(String reason) throws Exception {
        call(manager, "POST", "/admin/terminations", TerminationIT.body(stay, reason, "Lý do đủ dài rồi", "2026-12-15"))
                .andExpect(status().isCreated());
    }

    private String body(String reason) {
        return "{\"items\":%s,\"photoIds\":[]%s}".formatted(allOk(), reason == null ? "" : ",\"leaveReason\":\"" + reason + "\"");
    }

    private ResultActions staffPost(String path, String reason) throws Exception {
        return call(staff, "POST", "/admin/bookings/" + stay + path, body(reason));
    }

    @Test
    void staffCheckOutUsesTheDecisionsReason() throws Exception {
        decide("SCHOOL");
        call(staff, "GET", "/admin/front-desk?q=SE180001", null).andExpect(jsonPath("$[0].terminationReason").value("SCHOOL"))
                .andExpect(jsonPath("$[0].leaveBy").value("2026-12-15"));
        for (String given : Arrays.asList("VOLUNTARY", null)) {
            staffPost("/check-out/preview", given).andExpect(status().isOk()).andExpect(jsonPath("$.leaveReason").value("SCHOOL"))
                    .andExpect(jsonPath("$.roomRefundAmount").value(2_100_000));
        }
        checkOutAndSettle(stay, body("VOLUNTARY")).andExpect(status().isOk()).andExpect(jsonPath("$.leaveReason").value("SCHOOL"))
                .andExpect(jsonPath("$.roomRefundAmount").value(2_100_000));
        assertThat(bookingStatus(stay)).isEqualTo("CHECKED_OUT");
        assertThat(count("SELECT sum(amount) FROM refunds WHERE student_id = ?", student)).isEqualTo(2_100_000);
    }

    /** The student checked out in the app; a clerk's old form still sends its own reason. The percent is read at settling. */
    @Test
    void reviewAfterSelfCheckOutUsesIt() throws Exception {
        decide("DISCIPLINE");
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_PENDING', check_out_date = '2026-12-09' WHERE id = ?").param(stay).update();
        staffPost("/checkout-review/preview", "VOLUNTARY").andExpect(status().isOk())
                .andExpect(jsonPath("$.leaveReason").value("DISCIPLINE")).andExpect(jsonPath("$.roomRefundAmount").value(0));
        staffPost("/checkout-review", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.leaveReason").value("DISCIPLINE"));
        setting(SettingKey.REFUND_PERCENT_DISCIPLINE, "20");
        call(token(student), "POST", "/me/bookings/" + stay + "/settlement/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.leaveReason").value("DISCIPLINE")).andExpect(jsonPath("$.roomRefundAmount").value(420_000));
    }

    @Test
    void withoutADecisionInForceNothingChanges() throws Exception {
        decide("SCHOOL");
        long id = jdbc.sql("SELECT id FROM terminations").query(Long.class).single();
        call(manager, "POST", "/admin/terminations/" + id + "/cancel", "{\"reason\":\"Đã xem xét lại hồ sơ\"}").andExpect(status().isOk());
        staffPost("/check-out/preview", "SCHOOL").andExpect(status().isForbidden());
        staffPost("/check-out/preview", null).andExpect(status().isUnprocessableContent());
        call(staff, "GET", "/admin/front-desk?q=SE180001", null).andExpect(jsonPath("$[0].terminationReason").doesNotExist());
    }
}
