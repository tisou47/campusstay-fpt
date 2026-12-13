package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 14: A, B, C (booking ids in that order) in room DOM_A-101, each with a 500,000 deposit; A and B with check-in records. */
abstract class DamageTestBase extends SelfServiceTestBase {

    static final Instant DEC_11 = Instant.parse("2026-12-11T03:00:00Z");

    @Autowired JobRunner jobs;

    long room;
    long a;
    long b;
    long c;
    long ba;
    long bb;
    long bc;

    @BeforeEach
    void threeInRoom() {
        room = room(r4, "101", Gender.MALE);
        a = student("SE140001", Gender.MALE);
        b = student("SE140002", Gender.MALE);
        c = student("SE140003", Gender.MALE);
        ba = booking(a, bed(room, "B1"), fall, "CHECKED_IN");
        bb = booking(b, bed(room, "B2"), fall, "CHECKED_IN");
        bc = booking(c, bed(room, "B3"), fall, "CHECKED_IN");
        for (long s : new long[] {a, b, c}) {
            heldDeposit(s);
        }
        checkInRecord(ba);
        checkInRecord(bb);
    }

    /** The student leaves on 11/12 reporting {@code conditions}, each non-OK item with a photo. */
    void selfCheckOut(long student, long booking, Map<String, String> conditions) throws Exception {
        // checkInRecord stamps the database's real now(); move those records to the business clock's past
        jdbc.sql("UPDATE inspection_records SET created_at = ? WHERE kind = 'CHECK_IN' AND created_at > ?")
                .params(ts(NOW), ts(DEC_11.plusSeconds(3 * 3600))).update();
        clock.set(DEC_11);
        Map<String, String> photos = new java.util.HashMap<>();
        for (String code : conditions.keySet()) {
            photos.put(code, photo(student, booking, "CHECK_OUT"));
        }
        call(token(student), "POST", "/me/bookings/" + booking + "/check-out",
                studentRecord(conditions, photos, photos(student, booking, "CHECK_OUT", 2))).andExpect(status().isOk());
    }

    String review(Map<String, String> conditions) {
        return "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(items(conditions));
    }

    void confirm(long booking, Map<String, String> conditions) throws Exception {
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review", review(conditions)).andExpect(status().isOk());
    }

    void aLeavesWithBrokenAirCon() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, Map.of("AIR_CON", "DAMAGED"));
        confirm(ba, Map.of("AIR_CON", "DAMAGED"));
    }

    List<String> shares(String item) {
        return jdbc.sql("""
                        SELECT s.booking_id || ':' || s.amount FROM damage_charge_shares s JOIN damage_charges c ON c.id = s.charge_id
                        WHERE c.item_code = ? ORDER BY s.booking_id""").param(item).query(String.class).list();
    }
}
