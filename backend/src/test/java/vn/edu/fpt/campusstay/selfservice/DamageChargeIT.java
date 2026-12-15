package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.fpt.campusstay.common.Gender;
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
class DamageChargeIT extends DamageTestBase {

    // R5: TC-198
    @Test
    void sharedItemSplitAmongEveryoneStaying() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, Map.of("AIR_CON", "DAMAGED"));
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review", review(Map.of("AIR_CON", "DAMAGED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.defaultDamage").value(2667000))
                .andExpect(jsonPath("$.review.statement.damageAmount").value(2667000))
                .andExpect(jsonPath("$.review.statement.refundAmount").value(0))
                .andExpect(jsonPath("$.review.statement.damageInvoiceAmount").value(2667000));
        assertThat(jdbc.sql("SELECT scope || ' ' || total_amount || ' ' || status || ' ' || booking_id FROM damage_charges")
                .query(String.class).list()).containsExactly("SHARED 8000000 PENDING " + ba);
        assertThat(shares("AIR_CON")).containsExactly(ba + ":2667000", bb + ":2667000", bc + ":2666000");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'DAMAGE_CHARGE_CREATE'")).isEqualTo(1);
        call(staff, "GET", "/admin/bookings/" + ba + "/checkout-review", null).andExpect(status().isOk());
    }

    /** At the desk: the numbers the clerk confirms are the ones the student gets, the shared damage split. */
    @Test
    void staffCheckOutPreviewEqualsStatement() throws Exception {
        checkInRecord(bc);
        clock.set(DEC_11);
        for (String path : List.of("/check-out/preview", "/check-out")) {
            call(staff, "POST", "/admin/bookings/" + ba + path, review(Map.of("AIR_CON", "DAMAGED"))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.defaultDamage").value(2667000))
                    .andExpect(jsonPath("$.damageAmount").value(2667000))
                    .andExpect(jsonPath("$.refundAmount").value(0))
                    .andExpect(jsonPath("$.damageInvoiceAmount").value(2667000));
            if (path.endsWith("/preview")) {
                assertThat(count("SELECT count(*) FROM damage_charges")).isZero();
            }
        }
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

    // R5: TC-202
    @Test
    void settlementIssuesRoommateInvoices() throws Exception {
        aLeavesWithBrokenAirCon();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.damageInvoiceAmount").value(2667000));
        assertThat(damageInvoices(b)).singleElement().asString().startsWith("2667000 ").contains("Điều hòa")
                .contains("DOM_A-101").contains("11/12/2026");
        assertThat(damageInvoices(c)).singleElement().asString().startsWith("2666000 ");
        assertThat(damageInvoices(a)).singleElement().asString().startsWith("2667000 ");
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

    /** Lát 23, lỗi 69: phần đã miễn của người rời không trỏ tới hóa đơn bồi thường của khoản khác. */
    // R5: TC-204
    @Test
    void issue_waivedLeaverShare_hasNoInvoice() throws Exception {
        checkInRecord(bc);
        selfCheckOut(a, ba, Map.of("AIR_CON", "DAMAGED", "DESK", "DAMAGED"));
        confirm(ba, Map.of("AIR_CON", "DAMAGED", "DESK", "DAMAGED"));
        long air = jdbc.sql("SELECT id FROM damage_charges WHERE item_code = 'AIR_CON'").query(Long.class).single();
        long desk = jdbc.sql("SELECT id FROM damage_charges WHERE item_code = 'DESK'").query(Long.class).single();
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/dispute",
                "{\"reason\":\"Điều hòa đã yếu từ khi tôi vào ở\"}").andExpect(status().isCreated());
        call(manager, "POST", "/admin/bookings/" + ba + "/dispute/decision", """
                {"charges":[{"chargeId":%d,"action":"WAIVE","reason":"Đã xem ảnh hai biên bản"},
                            {"chargeId":%d,"action":"KEEP","reason":"Đã xem ảnh hai biên bản"}]}""".formatted(air, desk))
                .andExpect(status().isOk());
        String sql = "SELECT invoice_id FROM damage_charge_shares WHERE charge_id = ? AND booking_id = ?";
        assertThat(jdbc.sql(sql).params(desk, ba).query(Long.class).optional()).isPresent();
        assertThat(jdbc.sql(sql).params(air, ba).query().singleRow().get("invoice_id")).isNull();
    }
}
