package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.registration.ConcurrencyIT;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 14 spec 3: damage charges made when the clerk confirms, split among those staying, invoiced at settlement. */
class DamageChargeIT extends SelfServiceTestBase {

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
        return "{\"items\":%s,\"photoIds\":[]}".formatted(items(conditions));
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

    @Test
    void sharedItemSplitAmongEveryoneStaying() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, Map.of("AIR_CON", "DAMAGED"));
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", review(Map.of("AIR_CON", "DAMAGED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.defaultDamage").value(2667000))
                .andExpect(jsonPath("$.review.statement.damageAmount").value(2667000))
                .andExpect(jsonPath("$.review.statement.refundAmount").value(0))
                .andExpect(jsonPath("$.review.statement.damageInvoiceAmount").value(2167000));
        assertThat(jdbc.sql("SELECT scope || ' ' || total_amount || ' ' || status || ' ' || booking_id FROM damage_charges")
                .query(String.class).list()).containsExactly("SHARED 8000000 PENDING " + ba);
        assertThat(shares("AIR_CON")).containsExactly(ba + ":2667000", bb + ":2667000", bc + ":2666000");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'DAMAGE_CHARGE_CREATE'")).isEqualTo(1);
        call(staff, "GET", "/admin/bookings/" + ba + "/checkout-review", null).andExpect(status().isOk());
    }

    @Test
    void personalItemOnlyLeaver() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, Map.of("DESK", "DAMAGED"));
        confirm(ba, Map.of("DESK", "DAMAGED"));
        assertThat(jdbc.sql("SELECT scope FROM damage_charges").query(String.class).single()).isEqualTo("PERSONAL");
        assertThat(shares("DESK")).containsExactly(ba + ":600000");
    }

    @Test
    void roommateWhoMovedInWithItBrokenIsSpared() throws Exception {
        checkInRecord(bc, "AIR_CON");
        selfCheckOut(a, ba, Map.of("AIR_CON", "DAMAGED"));
        confirm(ba, Map.of("AIR_CON", "DAMAGED"));
        assertThat(shares("AIR_CON")).containsExactly(ba + ":4000000", bb + ":4000000");
    }

    @Test
    void sameDamageChargedOnce() throws Exception {
        aLeavesWithBrokenAirCon();
        selfCheckOut(b, bb, Map.of("AIR_CON", "DAMAGED"));
        call(staff, "POST", "/admin/bookings/" + bb + "/checkout-review", review(Map.of("AIR_CON", "DAMAGED")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.review.statement.damageAmount").value(0));
        assertThat(count("SELECT count(*) FROM damage_charges")).isEqualTo(1);
    }

    @Test
    void replacedItemChargedAgain() throws Exception {
        aLeavesWithBrokenAirCon();
        long d = student("SE140004", Gender.MALE);
        long bd = booking(d, bed(room, "B4"), fall, "CHECKED_IN");
        checkInRecord(bd);
        jdbc.sql("UPDATE inspection_records SET created_at = ? WHERE booking_id = ?").params(ts(DEC_11.plusSeconds(3600)), bd)
                .update();
        selfCheckOut(b, bb, Map.of("AIR_CON", "DAMAGED"));
        clock.set(DEC_11.plusSeconds(7200));
        confirm(bb, Map.of("AIR_CON", "DAMAGED"));
        assertThat(count("SELECT count(*) FROM damage_charges WHERE booking_id = ?", bb)).isEqualTo(1);
    }

    @Test
    void checkedOutRoommateNotCharged() throws Exception {
        long d = student("SE140004", Gender.MALE);
        booking(d, bed(room, "B4"), fall, "CHECKED_OUT");
        aLeavesWithBrokenAirCon();
        assertThat(shares("AIR_CON")).hasSize(3).noneMatch(s -> s.startsWith((bc + 1) + ":"));
    }

    @Test
    void roommatesNotified() throws Exception {
        aLeavesWithBrokenAirCon();
        String body = jdbc.sql("SELECT body FROM notifications WHERE student_id = ? AND title = 'Bồi thường đồ dùng chung'")
                .param(b).query(String.class).single();
        assertThat(body).contains("Điều hòa").contains("8.000.000").contains("2.667.000").contains("10:00 14/12/2026");
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ? AND title = 'Bồi thường đồ dùng chung'")
                .param(c).query(String.class).single()).contains("2.666.000");
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Bồi thường đồ dùng chung'", a))
                .isZero();
    }

    @Test
    void previewWritesNothing() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, Map.of("AIR_CON", "DAMAGED"));
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review/preview", review(Map.of("AIR_CON", "DAMAGED")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(2667000))
                .andExpect(jsonPath("$.defaultDamage").value(2667000));
        assertThat(count("SELECT count(*) FROM damage_charges")).isZero();
    }

    /** Review focus 1: two leavers of one room confirmed at once charge the broken air-con once. */
    @Test
    void concurrentConfirmsChargeOnce() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, Map.of("AIR_CON", "DAMAGED"));
        selfCheckOut(b, bb, Map.of("AIR_CON", "DAMAGED"));
        List<MvcResult> results = ConcurrencyIT.race(List.<Callable<MvcResult>>of(
                () -> call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", review(Map.of("AIR_CON", "DAMAGED"))).andReturn(),
                () -> call(staff, "POST", "/admin/bookings/" + bb + "/checkout-review", review(Map.of("AIR_CON", "DAMAGED"))).andReturn()));
        assertThat(results).allMatch(r -> r.getResponse().getStatus() == 200);
        assertThat(count("SELECT count(*) FROM damage_charges")).isEqualTo(1);
    }

    // ---------------------------------------------------------------- Task 3: invoices at settlement

    List<String> damageInvoices(long student) {
        return jdbc.sql("""
                        SELECT i.amount || ' ' || l.description FROM invoices i JOIN invoice_lines l ON l.invoice_id = i.id
                        WHERE i.student_id = ? AND i.kind = 'DAMAGE' ORDER BY i.id""").param(student).query(String.class).list();
    }

    @Test
    void settlementIssuesRoommateInvoices() throws Exception {
        aLeavesWithBrokenAirCon();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.damageInvoiceAmount").value(2167000));
        assertThat(damageInvoices(b)).singleElement().asString().startsWith("2667000 ").contains("Điều hòa")
                .contains("DOM_A-101").contains("11/12/2026");
        assertThat(damageInvoices(c)).singleElement().asString().startsWith("2666000 ");
        assertThat(damageInvoices(a)).singleElement().asString().startsWith("2167000 ");
        assertThat(jdbc.sql("SELECT status FROM damage_charges").query(String.class).single()).isEqualTo("ISSUED");
        assertThat(count("SELECT count(*) FROM damage_charge_shares WHERE invoice_id IS NULL")).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Hóa đơn bồi thường đồ dùng chung'", b))
                .isEqualTo(1);
        BigDecimal bInvoiceBooking = jdbc.sql("SELECT booking_id FROM invoices WHERE student_id = ? AND kind = 'DAMAGE'")
                .param(b).query(BigDecimal.class).single();
        assertThat(bInvoiceBooking.longValue()).isEqualTo(bb);
    }

    @Test
    void timeoutIssuesToo() throws Exception {
        aLeavesWithBrokenAirCon();
        clock.set(DEC_11.plus(Duration.ofHours(72)));
        jobs.tick(clock.instant(), true);
        assertThat(bookingStatus(ba)).isEqualTo("CHECKED_OUT");
        assertThat(damageInvoices(b)).hasSize(1);
        assertThat(damageInvoices(c)).hasSize(1);
    }

    /** Review focus 4: a roommate who left before the settlement still gets their invoice, on their old booking. */
    @Test
    void roommateLeftBeforeSettlement() throws Exception {
        aLeavesWithBrokenAirCon();
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(bc).update();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT booking_id FROM invoices WHERE student_id = ? AND kind = 'DAMAGE'").param(c)
                .query(Long.class).single()).isEqualTo(bc);
    }
}
