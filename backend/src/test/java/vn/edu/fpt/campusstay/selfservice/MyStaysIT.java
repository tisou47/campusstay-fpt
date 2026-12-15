package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 17 spec 6.1: every stay of the student, with what they may do and by when; the catalog for their records. */
class MyStaysIT extends DamageTestBase {

    ResultActions stays(long studentId) throws Exception {
        return call(token(studentId), "GET", "/me/stays", null).andExpect(status().isOk());
    }

    /** {@code path} under the stay of {@code booking}. */
    <T> T of(long studentId, long booking, String path) throws Exception {
        List<T> found = read(stays(studentId), "$[?(@.bookingId == " + booking + ")]." + path);
        assertThat(found).hasSize(1);
        return found.getFirst();
    }

    @Test
    void twoTerms_bothListed() throws Exception {
        long next = booking(a, bed(room, "B4"), spring, "ASSIGNED");
        stays(a).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].bookingId").value(next)).andExpect(jsonPath("$[0].termId").value(spring))
                .andExpect(jsonPath("$[0].termName").value("SPRING2027")).andExpect(jsonPath("$[0].status").value("ASSIGNED"))
                .andExpect(jsonPath("$[1].bookingId").value(ba)).andExpect(jsonPath("$[1].room").value("DOM_A-101"))
                .andExpect(jsonPath("$[1].bedLabel").value("B1")).andExpect(jsonPath("$[1].status").value("CHECKED_IN"))
                .andExpect(jsonPath("$[1].startDate").value("2026-09-07")).andExpect(jsonPath("$[1].endDate").value("2026-12-31"))
                .andExpect(jsonPath("$[1].checkInDate").value("2026-09-07")).andExpect(jsonPath("$[1].checkOutDate").isEmpty())
                .andExpect(jsonPath("$[1].sharedDamages.length()").value(0));
    }

    @Test
    void checkedOut_stillListed() throws Exception {
        selfCheckOut(a, ba, Map.of());
        confirm(ba, Map.of());
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk());
        stays(a).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].status").value("CHECKED_OUT"))
                .andExpect(jsonPath("$[0].checkOutDate").value("2026-12-11"))
                .andExpect(jsonPath("$[0].reviewDueAt").isEmpty());
    }

    @Test
    void transferred_listed() throws Exception {
        jdbc.sql("UPDATE bookings SET status = 'TRANSFERRED', check_out_date = '2026-10-01' WHERE id = ?").param(ba).update();
        long moved = booking(a, bed(room, "B4"), fall, "CHECKED_IN");
        stays(a).andExpect(jsonPath("$[0].bookingId").value(moved)).andExpect(jsonPath("$[1].status").value("TRANSFERRED"));
    }

    @Test
    void beforeWindow_notAllowedWithDate() throws Exception {
        long next = booking(a, bed(room, "B4"), spring, "ASSIGNED");
        int early = SettingKey.CHECKIN_EARLY_DAYS.defaultValue().transform(Integer::parseInt);
        assertThat(this.<String>of(a, next, "checkInFrom")).isEqualTo(java.time.LocalDate.parse("2027-01-04").minusDays(early).toString());
        assertThat(this.<Boolean>of(a, next, "checkInAllowed")).isFalse();
    }

    @Test
    void windowOpen_allowed() throws Exception {
        long next = booking(a, bed(room, "B4"), spring, "ASSIGNED");
        // 00:30 on the first day in Vietnam, still the day before in UTC
        String from = of(a, next, "checkInFrom");
        clock.set(Instant.parse(from + "T00:30:00Z").minus(Duration.ofHours(7)));
        assertThat(this.<Boolean>of(a, next, "checkInAllowed")).isTrue();
        assertThat(this.<Boolean>of(a, ba, "checkInAllowed")).isFalse(); // already in
        jdbc.sql("UPDATE academic_terms SET status = 'CLOSED' WHERE id = ?").param(spring).update();
        assertThat(this.<Boolean>of(a, next, "checkInAllowed")).isFalse();
    }

    @Test
    void rollover_notAllowed() throws Exception {
        long next = booking(a, bed(room, "B1"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(ba, next).update();
        clock.set(Instant.parse("2027-01-04T03:00:00Z"));
        assertThat(this.<Boolean>of(a, next, "rollsOver")).isTrue();
        assertThat(this.<Boolean>of(a, next, "checkInAllowed")).isFalse();
        assertThat(this.<Boolean>of(a, next, "renewedSameBed")).isFalse();
        assertThat(this.<Boolean>of(a, ba, "renewedSameBed")).isTrue();
        assertThat(this.<Boolean>of(a, ba, "rollsOver")).isFalse();
        // moved to another bed since: no rollover any more
        jdbc.sql("UPDATE bookings SET bed_space_id = ? WHERE id = ?").params(bed(room, "B4"), next).update();
        assertThat(this.<Boolean>of(a, next, "checkInAllowed")).isTrue();
        assertThat(this.<Boolean>of(a, ba, "renewedSameBed")).isFalse();
    }

    @Test
    void reportDue_untilSubmitted() throws Exception {
        jdbc.sql("DELETE FROM inspection_records WHERE booking_id = ?").param(ba).update();
        assertThat(this.<Object>of(a, ba, "reportDueAt")).isNull(); // staff checked them in
        jdbc.sql("UPDATE bookings SET status = 'ASSIGNED', check_in_date = NULL WHERE id = ?").param(ba).update();
        call(token(a), "POST", "/me/bookings/" + ba + "/check-in", null).andExpect(status().isOk());
        assertThat(this.<String>of(a, ba, "reportDueAt")).isEqualTo("2026-12-10T03:00:00Z");
        call(token(a), "POST", "/me/bookings/" + ba + "/inspections",
                withKind(studentRecord(Map.of(), Map.of(), photos(a, ba, "CHECK_IN", 2)), "CHECK_IN")).andExpect(status().isCreated());
        assertThat(this.<Object>of(a, ba, "reportDueAt")).isNull();
    }

    @Test
    void reviewDueAndDispute() throws Exception {
        selfCheckOut(a, ba, Map.of());
        assertThat(this.<Object>of(a, ba, "reviewDueAt")).isNull();
        confirm(ba, Map.of());
        assertThat(this.<String>of(a, ba, "reviewDueAt")).isEqualTo("2026-12-14T03:00:00Z");
        assertThat(this.<Object>of(a, ba, "disputedAt")).isNull();
        assertThat(this.<Boolean>of(a, ba, "disputed")).isFalse();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/dispute",
                "{\"reason\":\"Tôi không đồng ý với bảng kê này\"}").andExpect(status().isCreated());
        assertThat(this.<String>of(a, ba, "disputedAt")).isEqualTo("2026-12-11T03:00:00Z");
        assertThat(this.<Boolean>of(a, ba, "disputed")).isTrue();
    }

    /** A roommate's dispute holds the leaver's statement too, but the leaver has not disputed, and still may. */
    @Test
    void roommateDispute_isNotTheLeavers() throws Exception {
        aLeavesWithBrokenAirCon();
        call(token(b), "POST", "/me/bookings/" + bb + "/settlement/dispute",
                "{\"reason\":\"Điều hòa hỏng từ trước khi tôi vào ở\"}").andExpect(status().isCreated());
        assertThat(this.<String>of(a, ba, "disputedAt")).isEqualTo("2026-12-11T03:00:00Z");
        assertThat(this.<Boolean>of(a, ba, "disputed")).isFalse();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/dispute",
                "{\"reason\":\"Tôi cũng không đồng ý với bảng kê\"}").andExpect(status().isCreated());
        assertThat(this.<Boolean>of(a, ba, "disputed")).isTrue();
    }

    @Test
    void roommateSeesOwnShareOnly() throws Exception {
        aLeavesWithBrokenAirCon();
        stays(a).andExpect(jsonPath("$[0].sharedDamages.length()").value(0)); // the leaver's share is in their statement
        long share = jdbc.sql("SELECT amount FROM damage_charge_shares WHERE booking_id = ?").param(bb).query(Long.class).single();
        stays(b).andExpect(jsonPath("$[0].sharedDamages.length()").value(1))
                .andExpect(jsonPath("$[0].sharedDamages[0].itemName").value("Điều hòa"))
                .andExpect(jsonPath("$[0].sharedDamages[0].total").value(8000000))
                .andExpect(jsonPath("$[0].sharedDamages[0].amount").value(share))
                .andExpect(jsonPath("$[0].sharedDamages[0].dueAt").value("2026-12-14T03:00:00Z"))
                .andExpect(jsonPath("$[0].sharedDamages[0].disputed").value(false));
        call(token(b), "POST", "/me/bookings/" + bb + "/settlement/dispute",
                "{\"reason\":\"Điều hòa hỏng từ trước khi tôi vào ở\"}").andExpect(status().isCreated());
        stays(b).andExpect(jsonPath("$[0].sharedDamages[0].disputed").value(true));
        stays(c).andExpect(jsonPath("$[0].sharedDamages[0].disputed").value(false)); // someone else's dispute is not theirs
        jdbc.sql("UPDATE damage_charge_shares SET amount = 0 WHERE booking_id = ?").param(bc).update();
        stays(c).andExpect(jsonPath("$[0].sharedDamages.length()").value(0));
    }

    @Test
    void settledDamage_notListed() throws Exception {
        aLeavesWithBrokenAirCon();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk());
        stays(b).andExpect(jsonPath("$[0].sharedDamages.length()").value(0)); // an invoice now
    }

    // R5: TC-035
    @Test
    void otherStudent_seesNothingOfMine() throws Exception {
        long other = student("SE140009", vn.edu.fpt.campusstay.common.Gender.MALE);
        stays(other).andExpect(jsonPath("$.length()").value(0));
        stays(b).andExpect(jsonPath("$[*].bookingId", not(hasItem((int) ba))));
        call(staff, "GET", "/me/stays", null).andExpect(status().isForbidden());
        call(null, "GET", "/me/stays", null).andExpect(status().isUnauthorized());
    }

    @Test
    void catalog_activeItemsAndLimits() throws Exception {
        jdbc.sql("UPDATE inspection_items SET active = FALSE WHERE code = 'SINK'").update();
        call(token(a), "GET", "/me/inspection-items", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(16))
                .andExpect(jsonPath("$.items[0].code").value("BED")).andExpect(jsonPath("$.items[0].name").value("Giường"))
                .andExpect(jsonPath("$.items[0].category").value("Nội thất")).andExpect(jsonPath("$.items[0].scope").value("PERSONAL"))
                .andExpect(jsonPath("$.items[0].damagePrice").value(1500000))
                .andExpect(jsonPath("$.items[*].code", not(hasItem("SINK"))))
                .andExpect(jsonPath("$.minOverviewPhotos").value(2)).andExpect(jsonPath("$.maxPhotos").value(25));
        setting(SettingKey.MIN_OVERVIEW_PHOTOS, "4");
        call(token(a), "GET", "/me/inspection-items", null).andExpect(jsonPath("$.minOverviewPhotos").value(4));
        call(staff, "GET", "/me/inspection-items", null).andExpect(status().isForbidden());
    }
}
