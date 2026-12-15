package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Manager side: application list, cancel with reason (test 10, 12), quota table (test 13). */
class AdminApplicationIT extends RegistrationTestBase {

    @Autowired RegistrationService registration;

    long r2;

    void setUp2() {
        r2 = roomType("R2", 2);
        room(buildingA, r2, "101", Gender.MALE);
        room(buildingA, r2, "201", Gender.FEMALE);
        price(spring, r2, 1_500_000);
    }

    @Test
    void search_underscoreIsLiteral() throws Exception {
        setUp2();
        applyNew(token(student("SE180001", Gender.MALE)), r2);
        applyNew(token(student("SE18_002", Gender.FEMALE)), r2);
        String apps = "/admin/terms/" + spring + "/applications";

        call(manager, "GET", apps + "?q=_", null)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].studentCode").value("SE18_002"));
        call(manager, "GET", apps + "?q=%25", null).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void list_filtersByStatusTypeGenderAndText() throws Exception {
        setUp2();
        long an = id(applyNew(token(student("SE180001", Gender.MALE)), r2));
        applyNew(token(student("SE180002", Gender.FEMALE)), r2);
        registration.markPaid(an);
        String apps = "/admin/terms/" + spring + "/applications";

        call(manager, "GET", apps, null).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2));
        call(manager, "GET", apps + "?status=PAID_WAITING_ALLOCATION", null)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].studentCode").value("SE180001"))
                .andExpect(jsonPath("$.items[0].fullName").value("Sinh viên SE180001"));
        call(manager, "GET", apps + "?gender=FEMALE&type=NEW&roomTypeId=" + r2, null).andExpect(jsonPath("$.total").value(1));
        call(manager, "GET", apps + "?q=se180002", null).andExpect(jsonPath("$.items[0].studentCode").value("SE180002"));

        clock.set(NOW.plus(Duration.ofDays(2)));
        call(manager, "GET", apps + "?status=EXPIRED", null).andExpect(jsonPath("$.items[0].studentCode").value("SE180002"));
        call(bearer(Role.DORM_STAFF), "GET", apps, null).andExpect(status().isOk());
    }

    // R5: TC-163
    @Test
    void managerCancel_needsReason_staffForbidden_paidNeedsRefund() throws Exception {
        setUp2();
        String an = token(student("SE180001", Gender.MALE));
        long app = id(applyNew(an, r2));
        registration.markPaid(app);
        String path = "/admin/applications/" + app + "/cancel";

        call(manager, "POST", path, "{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        call(manager, "POST", path, "{\"reason\":\"  \"}").andExpect(status().isBadRequest());
        call(bearer(Role.DORM_STAFF), "POST", path, "{\"reason\":\"Sai\"}").andExpect(status().isForbidden());
        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(1);

        call(manager, "POST", path, "{\"reason\":\"Sinh viên xin rút\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.refundRequired").value(true))
                .andExpect(jsonPath("$.application.status").value("CANCELLED"))
                .andExpect(jsonPath("$.application.cancelReason").value("Sinh viên xin rút"));
        assertThat(remaining(an, r2, Gender.MALE)).isEqualTo(2);
        call(manager, "POST", path, "{\"reason\":\"Lần hai\"}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    // R5: TC-157
    @Test
    void managerCancelsPending_noRefund() throws Exception {
        setUp2();
        long app = id(applyNew(token(student("SE180001", Gender.MALE)), r2));
        call(manager, "POST", "/admin/applications/" + app + "/cancel", "{\"reason\":\"Trùng đơn\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.refundRequired").value(false));
    }

    @Test
    void quotaTable_showsEveryColumn() throws Exception {
        setUp2();
        long r4 = roomType("R4", 4);
        long room4 = room(buildingA, r4, "102", Gender.MALE);
        price(spring, r4, 2_000_000);
        jdbc.sql("UPDATE bed_spaces SET status = 'MAINTENANCE' WHERE id = ?").param(bed(room4, "B4")).update();
        booking(student("SE180009", Gender.MALE), bed(room4, "B1"), spring, "ASSIGNED");
        applyNew(token(student("SE180001", Gender.MALE)), r4);
        long paid = id(applyNew(token(student("SE180003", Gender.MALE)), r4));
        registration.markPaid(paid);

        call(manager, "GET", "/admin/terms/" + spring + "/quota", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[?(@.roomTypeCode == 'R4' && @.gender == 'MALE')].capacity").value(3))
                .andExpect(jsonPath("$[?(@.roomTypeCode == 'R4' && @.gender == 'MALE')].booked").value(1))
                .andExpect(jsonPath("$[?(@.roomTypeCode == 'R4' && @.gender == 'MALE')].holding").value(1))
                .andExpect(jsonPath("$[?(@.roomTypeCode == 'R4' && @.gender == 'MALE')].paidWaiting").value(1))
                .andExpect(jsonPath("$[?(@.roomTypeCode == 'R4' && @.gender == 'MALE')].remaining").value(0))
                .andExpect(jsonPath("$[?(@.roomTypeCode == 'R4' && @.gender == 'FEMALE')].capacity").value(0));
        call(manager, "GET", "/admin/terms/999999/quota", null).andExpect(status().isNotFound());
    }
}
