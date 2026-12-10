package vn.edu.fpt.campusstay.operations;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.registration.QuotaService;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 9 §9 tests 1–2 (dashboard ITs reuse the package-private OperationsTestBase, slice-8 ruling). */
class DashboardOccupancyIT extends OperationsTestBase {

    @Autowired QuotaService quota;

    @Test
    void handComputed() throws Exception {
        long r10 = roomType("R10", 10);
        long room = room(r10, "110", Gender.MALE);
        jdbc.sql("UPDATE bed_spaces SET status = 'MAINTENANCE' WHERE id = ?").param(bed(room, "B1")).update();
        String[] statuses = {"CHECKED_IN", "CHECKED_IN", "CHECKED_IN", "CHECKED_IN", "ASSIGNED", "ASSIGNED", "NO_SHOW", "TRANSFERRED"};
        for (int i = 0; i < statuses.length; i++) {
            booking(student("SE18000" + i, Gender.MALE), bed(room, "B" + (i + 2)), fall, statuses[i]);
        }
        // An inactive room's beds are not in the denominator, whatever lives there.
        long closed = room(r4, "120", Gender.MALE);
        jdbc.sql("UPDATE rooms SET status = 'INACTIVE' WHERE id = ?").param(closed).update();

        call(staff, "GET", "/dashboard/occupancy?termId=" + fall, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.term.id").value(fall))
                .andExpect(jsonPath("$.total.usableBeds").value(9))
                .andExpect(jsonPath("$.total.checkedIn").value(4))
                .andExpect(jsonPath("$.total.assigned").value(2))
                .andExpect(jsonPath("$.total.vacant").value(3))
                .andExpect(jsonPath("$.total.maintenanceBeds").value(1))
                .andExpect(jsonPath("$.total.rate").value(66.7))
                .andExpect(jsonPath("$.buildings[0].key").value("DOM_A"))
                .andExpect(jsonPath("$.buildings[0].rate").value(66.7))
                .andExpect(jsonPath("$.roomTypes.length()").value(1))
                .andExpect(jsonPath("$.roomTypes[0].gender").value("MALE"))
                .andExpect(jsonPath("$.roomTypes[0].usableBeds").value(9));
    }

    @Test
    void defaultTerm_isTheActiveOne_thenTheNextOpen() throws Exception {
        call(staff, "GET", "/dashboard/occupancy", null).andExpect(jsonPath("$.term.id").value(fall));
        jdbc.sql("UPDATE academic_terms SET status = 'CLOSED' WHERE id = ?").param(fall).update();
        call(staff, "GET", "/dashboard/occupancy", null).andExpect(jsonPath("$.term.id").value(spring));
    }

    @Test
    void noBeds_rateZero() throws Exception {
        call(staff, "GET", "/dashboard/occupancy?termId=" + spring, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.usableBeds").value(0))
                .andExpect(jsonPath("$.total.rate").value(0.0));
        call(staff, "GET", "/dashboard/occupancy?termId=999999", null).andExpect(status().isNotFound());
    }

    @Test
    void applications_countByStatus_quotaIsQuotaService() throws Exception {
        long room = room(r4, "101", Gender.FEMALE);
        String[] statuses = {"PENDING_PAYMENT", "PAID_WAITING_ALLOCATION", "PAID_WAITING_ALLOCATION", "EXPIRED", "CANCELLED"};
        for (int i = 0; i < statuses.length; i++) {
            long s = student("SE19000" + i, Gender.FEMALE);
            jdbc.sql("""
                            INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                            VALUES (?, ?, ?, 'FEMALE', 'NEW', ?, ?, ?)""")
                    .params(s, spring, r4, statuses[i], ts(NOW.plusSeconds(3600)), ts(NOW)).update();
        }
        booking(student("SE190009", Gender.FEMALE), bed(room, "B1"), spring, "ASSIGNED");

        String body = call(staff, "GET", "/dashboard/applications?termId=" + spring, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.byStatus.PENDING_PAYMENT").value(1))
                .andExpect(jsonPath("$.byStatus.PAID_WAITING_ALLOCATION").value(2))
                .andExpect(jsonPath("$.byStatus.ALLOCATED").value(0))
                .andExpect(jsonPath("$.byStatus.EXPIRED").value(1))
                .andExpect(jsonPath("$.byStatus.CANCELLED").value(1))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> rows = JsonPath.read(body, "$.quota");
        List<QuotaService.QuotaRow> expected = quota.rows(spring);
        assertThat(rows).hasSize(expected.size());
        for (int i = 0; i < expected.size(); i++) {
            assertThat(((Number) rows.get(i).get("remaining")).longValue()).isEqualTo(expected.get(i).remaining());
            assertThat(((Number) rows.get(i).get("roomTypeId")).longValue()).isEqualTo(expected.get(i).roomTypeId());
        }
        assertThat(expected.stream().filter(r -> r.roomTypeId() == r4 && r.gender() == Gender.FEMALE).findFirst().orElseThrow()
                .remaining()).isEqualTo(4 - 1 - 1 - 2);
    }
}
