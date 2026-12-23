package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Records list what the bed and the room hold, and tell the register what they found (spec 2026-12-22-tai-san-phong §4.2 rules 5–7). */
class RecordFromRegisterIT extends SelfServiceTestBase {

    @Autowired JobRunner jobs;

    long room;
    long a;
    long ba;

    @BeforeEach
    void oneStudent() {
        room = room(r4, "101", Gender.MALE);
        a = student("SE150001", Gender.MALE);
        ba = booking(a, bed(room, "B1"), fall, "ASSIGNED");
        heldDeposit(a);
    }

    void gone(long roomId, String bed, String code) {
        jdbc.sql("UPDATE room_assets SET removed_at = now() WHERE id = ?").param(asset(roomId, bed, code)).update();
    }

    void broken(String bed, String code) {
        jdbc.sql("UPDATE room_assets SET condition = 'DAMAGED' WHERE id = ?").param(asset(room, bed, code)).update();
    }

    String condition(long asset) {
        return jdbc.sql("SELECT condition FROM room_assets WHERE id = ?").param(asset).query(String.class).single();
    }

    static String without(String body, String code) {
        return body.replaceAll("\\{\"code\":\"" + code + "\"[^}]*},?", "").replace(",]", "]");
    }

    ResultActions listed(long booking) throws Exception {
        return call(staff, "GET", "/admin/bookings/" + booking + "/inspection-items", null).andExpect(status().isOk());
    }

    /** Checks in by the app, the record still due. */
    void selfCheckIn() throws Exception {
        call(token(a), "POST", "/me/bookings/" + ba + "/check-in", null).andExpect(status().isOk());
    }

    ResultActions submitCheckIn(Map<String, String> conditions) throws Exception {
        Map<String, String> photos = new java.util.HashMap<>();
        for (String c : conditions.keySet()) {
            photos.put(c, photo(a, ba, "CHECK_IN"));
        }
        return call(token(a), "POST", "/me/bookings/" + ba + "/inspections",
                withKind(studentRecord(conditions, photos, photos(a, ba, "CHECK_IN", 2)), "CHECK_IN"));
    }

    String checkOutBody(String items) {
        return "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(items);
    }

    ResultActions previewCheckOut(String items) throws Exception {
        return call(staff, "POST", "/admin/bookings/" + ba + "/check-out/preview", checkOutBody(items)).andExpect(status().isOk());
    }

    ResultActions checkOut(String items) throws Exception {
        return call(staff, "POST", "/admin/bookings/" + ba + "/check-out", checkOutBody(items)).andExpect(status().isOk());
    }

    @Test
    void fanRoomHasNoAirConditioner() throws Exception {
        gone(room, null, "AIR_CON");
        listed(ba).andExpect(jsonPath("$[*].code", not(hasItem("AIR_CON")))).andExpect(jsonPath("$[0].code").value("BED"))
                .andExpect(jsonPath("$[0].name").value("Giường")).andExpect(jsonPath("$[0].category").value("Nội thất"))
                .andExpect(jsonPath("$[0].scope").value("PERSONAL")).andExpect(jsonPath("$[0].damagePrice").value(1500000))
                .andExpect(jsonPath("$[0].condition").value("OK"));
        checkIn(staff, ba, allOk(), null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("UNKNOWN_ITEM"));
        checkIn(staff, ba, without(allOk(), "AIR_CON"), null).andExpect(status().isOk());
        call(bearer(Role.SUPER_ADMIN), "GET", "/admin/bookings/" + ba + "/inspection-items", null).andExpect(status().isForbidden());
        call(staff, "GET", "/admin/bookings/999999/inspection-items", null).andExpect(status().isNotFound());
    }

    @Test
    void eachBedSeesItsOwnThings() throws Exception {
        gone(room, "B1", "DESK");
        long bb = booking(student("SE150002", Gender.MALE), bed(room, "B2"), fall, "ASSIGNED");
        listed(ba).andExpect(jsonPath("$[*].code", not(hasItem("DESK"))));
        listed(bb).andExpect(jsonPath("$[*].code", hasItem("DESK")));
        checkIn(staff, bb, without(allOk(), "DESK"), null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_ITEMS")).andExpect(jsonPath("$.details.missing", contains("DESK")));
    }

    @Test
    void staffRecordSetsTheRegister() throws Exception {
        long desk = asset(room, "B1", "DESK");
        long other = asset(room, "B2", "DESK");
        long door = asset(room, null, "DOOR");
        broken(null, "DOOR");
        checkIn(staff, ba, items(Map.of("DESK", "DAMAGED")), null).andExpect(status().isOk());
        assertThat(condition(desk)).isEqualTo("DAMAGED");
        assertThat(condition(other)).isEqualTo("OK");
        assertThat(condition(door)).isEqualTo("OK");
        long record = jdbc.sql("SELECT id FROM inspection_records WHERE booking_id = ?").param(ba).query(Long.class).single();
        assertThat(count("SELECT count(*) FROM room_asset_events WHERE source = 'INSPECTION' AND source_id = ? AND actor_id IS NOT NULL",
                record)).isEqualTo(2); // the two that changed, not one per line of the record
    }

    @Test
    void studentCheckInOnlyMakesThingsWorse() throws Exception {
        broken(null, "DOOR");
        selfCheckIn();
        submitCheckIn(Map.of("DESK", "MISSING")).andExpect(status().isCreated());
        assertThat(condition(asset(room, "B1", "DESK"))).isEqualTo("MISSING");
        assertThat(condition(asset(room, null, "DOOR"))).isEqualTo("DAMAGED");
    }

    /** Spec §2: never charged for what was broken before they came, even when they tapped "Tất cả Tốt" on it. */
    @Test
    void okOnAThingAlreadyBrokenIsNotChargedLater() throws Exception {
        broken("B1", "DESK");
        broken(null, "AIR_CON");
        selfCheckIn();
        submitCheckIn(Map.of()).andExpect(status().isCreated());
        assertThat(jdbc.sql("""
                        SELECT e->>'code' || ':' || (e->>'condition') || ':' || (e->>'note') FROM inspection_records r,
                            jsonb_array_elements(r.items) e WHERE r.booking_id = ? AND e->>'condition' <> 'OK' ORDER BY 1""")
                .param(ba).query(String.class).list()).containsExactly(
                "AIR_CON:DAMAGED:Sinh viên chọn Tốt; sổ tài sản đã ghi hỏng từ trước",
                "DESK:DAMAGED:Sinh viên chọn Tốt; sổ tài sản đã ghi hỏng từ trước");
        previewCheckOut(items(Map.of("DESK", "DAMAGED", "AIR_CON", "DAMAGED"))).andExpect(jsonPath("$.damageAmount").value(0));
    }

    /** App 1.3.0 after a change of term: the old room only waits for its settlement, the new one needs the record. */
    @Test
    void withoutBookingIdAStayAlreadyLeftIsNotAsked() throws Exception {
        long next = room(r4, "102", Gender.MALE);
        gone(next, null, "AIR_CON");
        long now = booking(a, bed(next, "B1"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN' WHERE id = ?").param(now).update();
        for (String left : List.of("CHECKOUT_PENDING", "CHECKOUT_REVIEW")) {
            jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(left, ba).update();
            mine(a, "").andExpect(status().isOk()).andExpect(jsonPath("$.items[*].code", not(hasItem("AIR_CON"))));
        }
    }

    @Test
    void selfCheckOutWaitsForStaff() throws Exception {
        checkIn(staff, ba, allOk(), null).andExpect(status().isOk());
        String photo = photo(a, ba, "CHECK_OUT");
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(Map.of("DESK", "DAMAGED"), Map.of("DESK", photo), photos(a, ba, "CHECK_OUT", 2))).andExpect(status().isOk());
        assertThat(condition(asset(room, "B1", "DESK"))).isEqualTo("OK");
        listed(ba).andExpect(jsonPath("$[*].code", hasItem("DESK")));
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", checkOutBody(items(Map.of("DESK", "DAMAGED"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.review.statement.damageAmount").value(600000));
        assertThat(condition(asset(room, "B1", "DESK"))).isEqualTo("DAMAGED");
    }

    @Test
    void autoAcceptKeepsWhatTheRegisterSays() throws Exception {
        broken("B1", "DESK");
        selfCheckIn();
        String deskBroken = items(Map.of("DESK", "DAMAGED"));
        previewCheckOut(deskBroken).andExpect(jsonPath("$.damageAmount").value(0)); // still due
        clock.set(NOW.plus(Duration.ofHours(25)));
        jobs.tick(clock.instant(), true);
        assertThat(jdbc.sql("""
                        SELECT string_agg(e->>'code' || ':' || (e->>'condition'), ',') FROM inspection_records r,
                            jsonb_array_elements(r.items) e WHERE r.booking_id = ? AND r.auto_accepted AND e->>'condition' <> 'OK'""")
                .param(ba).query(String.class).single()).isEqualTo("DESK:DAMAGED");
        previewCheckOut(deskBroken).andExpect(jsonPath("$.damageAmount").value(0));
        checkOut(deskBroken).andExpect(jsonPath("$.damageAmount").value(0));
    }

    /** The register must not learn of the damage before the overdue check-in record is closed from it. */
    @Test
    void leavingWithTheRecordStillDueStillPaysForNewDamage() throws Exception {
        selfCheckIn();
        String deskBroken = items(Map.of("DESK", "DAMAGED"));
        previewCheckOut(deskBroken).andExpect(jsonPath("$.damageAmount").value(600000));
        checkOut(deskBroken).andExpect(jsonPath("$.damageAmount").value(600000));
        assertThat(condition(asset(room, "B1", "DESK"))).isEqualTo("DAMAGED");
    }

    @Test
    void addedDuringTheStayIsNotCharged_removedIsNotAsked() throws Exception {
        gone(room, null, "CURTAIN");
        checkIn(staff, ba, without(allOk(), "CURTAIN"), null).andExpect(status().isOk());
        long curtain = jdbc.sql("SELECT id FROM inspection_items WHERE code = 'CURTAIN'").query(Long.class).single();
        call(manager, "POST", "/admin/rooms/" + room + "/assets", "{\"itemId\":" + curtain + "}").andExpect(status().isCreated());
        gone(room, null, "AIR_CON");
        checkOut(without(items(Map.of("CURTAIN", "MISSING")), "AIR_CON")).andExpect(jsonPath("$.damageAmount").value(0));
    }

    @Test
    void registerChangedWhileFillingIn() throws Exception {
        gone(room, null, "AIR_CON");
        String filled = without(allOk(), "AIR_CON");
        long airCon = jdbc.sql("SELECT id FROM inspection_items WHERE code = 'AIR_CON'").query(Long.class).single();
        call(manager, "POST", "/admin/rooms/" + room + "/assets", "{\"itemId\":" + airCon + "}").andExpect(status().isCreated());
        checkIn(staff, ba, filled, null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_ITEMS")).andExpect(jsonPath("$.details.missing", contains("AIR_CON")));
        checkIn(staff, ba, allOk(), null).andExpect(status().isOk());
    }

    @Test
    void transferRecordFollowsTheNewBed() throws Exception {
        long next = room(r4, "102", Gender.MALE);
        gone(next, null, "AIR_CON");
        checkIn(staff, ba, allOk(), null).andExpect(status().isOk());
        long bed = bed(next, "B1");
        call(staff, "GET", "/admin/bookings/" + ba + "/inspection-items?bedSpaceId=" + bed, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", not(hasItem("AIR_CON"))));
        call(manager, "POST", "/admin/bookings/" + ba + "/transfer", """
                {"bedSpaceId":%d,"reason":"Phòng cũ ồn","inspection":{"items":%s,"photoIds":[]}}"""
                .formatted(bed, without(items(Map.of("DESK", "DAMAGED")), "AIR_CON"))).andExpect(status().isOk());
        assertThat(condition(asset(next, "B1", "DESK"))).isEqualTo("DAMAGED");
        assertThat(condition(asset(room, "B1", "DESK"))).isEqualTo("OK");
    }

    // ---- GET /me/inspection-items

    ResultActions mine(long student, String query) throws Exception {
        return call(token(student), "GET", "/me/inspection-items" + query, null);
    }

    @Test
    void withoutBookingIdTheCurrentStayWins() throws Exception {
        long next = room(r4, "102", Gender.MALE);
        gone(next, null, "AIR_CON");
        long later = booking(a, bed(next, "B1"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN' WHERE id = ?").param(ba).update();
        mine(a, "").andExpect(status().isOk()).andExpect(jsonPath("$.items[*].code", hasItem("AIR_CON")))
                .andExpect(jsonPath("$.items[0].condition").value("OK"));
        mine(a, "?bookingId=" + later).andExpect(status().isOk()).andExpect(jsonPath("$.items[*].code", not(hasItem("AIR_CON"))));
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(ba).update();
        mine(a, "").andExpect(jsonPath("$.items[*].code", not(hasItem("AIR_CON"))));
        List<Long> others = List.of(student("SE150003", Gender.MALE));
        mine(others.getFirst(), "?bookingId=" + ba).andExpect(status().isNotFound());
        mine(others.getFirst(), "").andExpect(status().isOk());
    }
}
