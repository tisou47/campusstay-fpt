package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.inventory.InventoryUsage;
import vn.edu.fpt.campusstay.registration.QuotaService;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 6.1: a booking waiting for its check-out review still holds its bed everywhere (plan table #1–#29). */
class CheckoutHoldsBedIT extends OperationsTestBase {

    @Autowired QuotaService quota;
    @Autowired InventoryUsage usage;
    @Autowired RolloverJob rollover;

    long room;
    long b1;

    long leaving(String status) {
        room = room(r4, "101", Gender.MALE);
        b1 = bed(room, "B1");
        long id = booking(student("SE130001", Gender.MALE), b1, fall, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(status, id).update();
        return id;
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void quotaCountsIt(String status) {
        leaving(status);
        assertThat(quota.rows(fall)).filteredOn(r -> r.roomTypeId() == r4 && r.gender() == Gender.MALE)
                .singleElement().satisfies(r -> assertThat(r.booked()).isEqualTo(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void allocationSkipsBed(String status) throws Exception {
        leaving(status);
        long other = room(r4, "102", Gender.MALE);
        long mover = booking(student("SE130002", Gender.MALE), bed(other, "B1"), fall, "CHECKED_IN");
        String body = call(manager, "GET", "/admin/bookings/" + mover + "/transfer-targets", null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Number> ids = com.jayway.jsonpath.JsonPath.read(body, "$[*].bedSpaceId");
        assertThat(ids.stream().map(Number::longValue)).doesNotContain(b1).contains(bed(room, "B2"));
        List<Number> occupants = com.jayway.jsonpath.JsonPath.read(body, "$[?(@.bedSpaceId == " + bed(room, "B2") + ")].occupants");
        assertThat(occupants).singleElement().satisfies(n -> assertThat(n.intValue()).isEqualTo(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void secondBookingSameBedRejected(String status) {
        leaving(status);
        long s = student("SE130003", Gender.MALE);
        assertThatThrownBy(() -> booking(s, b1, fall, "ASSIGNED")).isInstanceOf(DuplicateKeyException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void roomEditBlocked(String status) {
        leaving(status);
        assertThat(usage.roomOccupied(room)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void dashboardCountsStaying(String status) throws Exception {
        leaving(status);
        call(staff, "GET", "/dashboard/occupancy?termId=" + fall, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.usableBeds").value(4))
                .andExpect(jsonPath("$.total.checkedIn").value(1))
                .andExpect(jsonPath("$.total.vacant").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void notRolledOver(String status) {
        long old = leaving(status);
        long studentId = jdbc.sql("SELECT student_id FROM bookings WHERE id = ?").param(old).query(Long.class).single();
        long next = jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, previous_booking_id)
                        VALUES (?, ?, ?, 'ASSIGNED', ?) RETURNING id""")
                .params(studentId, b1, spring, old).query(Long.class).single();
        assertThat(rollover.run(LocalDate.parse("2027-01-04"))).isEmpty();
        assertThat(bookingStatus(old)).isEqualTo(status);
        assertThat(bookingStatus(next)).isEqualTo("ASSIGNED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void myRoomStillShown(String status) throws Exception {
        long id = leaving(status);
        long studentId = jdbc.sql("SELECT student_id FROM bookings WHERE id = ?").param(id).query(Long.class).single();
        call(token(studentId), "GET", "/me/room", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value(status));
    }
}
