package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.payment.PaymentService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec §8.2–8.3 and tests 7–10, 12: check-out, deposit settlement, damage invoices, forced leave. FALL_2026 runs
 * 2026-09-07..2026-12-31 (115 days), room R4 3,000,000.
 */
class CheckOutIT extends OperationsTestBase {

    static final Instant LAST_DAY = Instant.parse("2026-12-31T03:00:00Z");

    @Autowired PaymentService payments;

    long student;
    long booking;

    @BeforeEach
    void checkedIn() {
        student = student("SE180001", Gender.MALE);
        booking = booking(student, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        heldDeposit(student);
    }

    /** A CHECK_IN record with every active item OK except {@code damaged} (pre-existing damage). */
    void checkInRecord(long bookingId, String... damaged) {
        jdbc.sql("""
                        INSERT INTO inspection_records (booking_id, kind, items, created_at)
                        SELECT ?, 'CHECK_IN', jsonb_agg(jsonb_build_object('code', code, 'name', name,
                            'condition', CASE WHEN code = ANY (CAST(? AS text[])) THEN 'DAMAGED' ELSE 'OK' END,
                            'damagePrice', damage_price) ORDER BY sort_order), now()
                        FROM inspection_items WHERE active""")
                .params(bookingId, damaged).update();
    }

    ResultActions checkOut(String token, long bookingId, String body) throws Exception {
        return call(token, "POST", "/admin/bookings/" + bookingId + "/check-out", body);
    }

    String body(Map<String, String> conditions, String extra) {
        return "{\"items\":%s,\"photoIds\":[]%s}".formatted(items(conditions), extra == null ? "" : "," + extra);
    }

    String depositStatus() {
        return jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(student).query(String.class).single();
    }

    @Test
    void damageBelowDeposit_refundsTheRest_depositSettled() throws Exception {
        checkInRecord(booking);
        clock.set(LAST_DAY);
        checkOut(staff, booking, body(Map.of("CEILING_LIGHT", "DAMAGED"), null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.depositAmount").value(500000))
                .andExpect(jsonPath("$.defaultDamage").value(300000))
                .andExpect(jsonPath("$.damageAmount").value(300000))
                .andExpect(jsonPath("$.roomRefundAmount").value(0))
                .andExpect(jsonPath("$.refundAmount").value(200000))
                .andExpect(jsonPath("$.continuing").value(false))
                .andExpect(jsonPath("$.changedItems", contains("CEILING_LIGHT")));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_OUT");
        assertThat(jdbc.sql("SELECT check_out_date FROM bookings WHERE id = ?").param(booking).query(LocalDate.class).single())
                .isEqualTo("2026-12-31");
        assertThat(depositStatus()).isEqualTo("SETTLED");
        assertThat(refunds(student)).hasSize(1);
        assertThat(refunds(student).getFirst()).containsEntry("kind", "DEPOSIT");
        assertThat(money(refunds(student).getFirst().get("amount"))).isEqualByComparingTo("200000");
        Map<String, Object> s = jdbc.sql("SELECT * FROM checkout_settlements WHERE booking_id = ?").param(booking).query().singleRow();
        assertThat(money(s.get("damage_amount"))).isEqualByComparingTo("300000");
        assertThat(money(s.get("unpaid_utility_amount"))).isEqualByComparingTo("0");
        assertThat(s.get("deposit_id")).isNotNull();
        assertThat(count("SELECT count(*) FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_OUT'", booking)).isEqualTo(1);
        // twice → 409, nothing new
        checkOut(staff, booking, body(Map.of(), null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        assertThat(refunds(student)).hasSize(1);
    }

    @Test
    void damageAboveDeposit_damageInvoiceForTheShortfall_paidByWebhook() throws Exception {
        checkInRecord(booking);
        clock.set(LAST_DAY);
        long invoiceId = ((Number) read(checkOut(staff, booking, body(Map.of("WARDROBE", "MISSING"), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refundAmount").value(0)), "$.damageInvoiceId")).longValue();
        Map<String, Object> inv = jdbc.sql("SELECT * FROM invoices WHERE id = ?").param(invoiceId).query().singleRow();
        assertThat(inv).containsEntry("kind", "DAMAGE").containsEntry("status", "UNPAID");
        assertThat(money(inv.get("amount"))).isEqualByComparingTo("700000");
        assertThat(((Number) inv.get("booking_id")).longValue()).isEqualTo(booking);
        assertThat(inv.get("application_id")).isNull();
        assertThat(((java.sql.Timestamp) inv.get("due_at")).toInstant()).isEqualTo(LAST_DAY.plus(java.time.Duration.ofDays(14)));
        assertThat(refunds(student)).isEmpty();
        assertThat(depositStatus()).isEqualTo("SETTLED");
        // the student sees it on their invoices page
        call(token(student), "GET", "/me/invoices", null).andExpect(jsonPath("$[?(@.kind == 'DAMAGE')]", hasSize(1)));

        // test 12: paid through the same path as the webhook → PAID, no application touched
        payments.receive("TEST", UUID.randomUUID().toString(), new BigDecimal("700000"), "TT " + inv.get("code"),
                clock.instant(), null);
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(invoiceId).query(String.class).single())
                .isEqualTo("PAID");
        assertThat(count("SELECT count(*) FROM room_applications")).isZero();
        assertThat(count("SELECT count(*) FROM deposits WHERE student_id = ? AND status = 'HELD'", student)).isZero();
    }

    @Test
    void leavingBeforeTheEnd_roomRefundAtLeavePercent() throws Exception {
        // 2026-12-09: 22 of 115 days left → 3,000,000 × 22/115 × 50% = 286,956 → 286,000
        checkOut(staff, booking, body(Map.of(), null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomRefundAmount").value(286000))
                .andExpect(jsonPath("$.refundAmount").value(500000))
                .andExpect(jsonPath("$.defaultDamage").value(0)); // no check-in record: nothing counts by default
        assertThat(refunds(student)).extracting(r -> r.get("kind")).containsExactly("ROOM_FEE", "DEPOSIT");
    }

    @Test
    void stayingNextTerm_depositKept_fullDamageInvoice() throws Exception {
        checkInRecord(booking);
        booking(student, bed(room(r4, "102", Gender.MALE), "B1"), spring, "ASSIGNED");
        clock.set(LAST_DAY);
        long invoiceId = ((Number) read(checkOut(staff, booking, body(Map.of("CURTAIN", "DAMAGED"), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$.continuing").value(true))
                .andExpect(jsonPath("$.refundAmount").value(0)), "$.damageInvoiceId")).longValue();
        assertThat(money(jdbc.sql("SELECT amount FROM invoices WHERE id = ?").param(invoiceId).query().singleValue()))
                .isEqualByComparingTo("500000");
        assertThat(depositStatus()).isEqualTo("HELD");
        assertThat(refunds(student)).isEmpty();
    }

    @Test
    void anActiveApplicationNextTerm_alsoCountsAsStaying() throws Exception {
        jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', 'PAID_WAITING_ALLOCATION', now(), now())""")
                .params(student, spring, r4).update();
        clock.set(LAST_DAY);
        checkOut(staff, booking, body(Map.of(), null)).andExpect(jsonPath("$.continuing").value(true))
                .andExpect(jsonPath("$.damageInvoiceId").doesNotExist());
        assertThat(depositStatus()).isEqualTo("HELD");
    }

    @Test
    void defaultDamage_onlyItemsThatWentFromOk_andOverrideNeedsAReason() throws Exception {
        checkInRecord(booking, "CURTAIN");
        clock.set(LAST_DAY);
        String body = body(Map.of("CURTAIN", "DAMAGED", "WARDROBE_KEY", "MISSING"), null);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out/preview", body).andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultDamage").value(100000))
                .andExpect(jsonPath("$.changedItems", contains("WARDROBE_KEY")))
                .andExpect(jsonPath("$.refundAmount").value(400000));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN"); // preview writes nothing

        checkOut(staff, booking, body(Map.of("CURTAIN", "DAMAGED", "WARDROBE_KEY", "MISSING"), "\"damageAmount\":50000"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DAMAGE_REASON_REQUIRED"));
        checkOut(staff, booking, body(Map.of("CURTAIN", "DAMAGED", "WARDROBE_KEY", "MISSING"), "\"damageAmount\":50000,\"damageReason\":\"  \""))
                .andExpect(status().isUnprocessableContent());
        checkOut(staff, booking, body(Map.of("CURTAIN", "DAMAGED", "WARDROBE_KEY", "MISSING"),
                "\"damageAmount\":50000,\"damageReason\":\"Chìa khóa tìm lại được một phần\""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(50000))
                .andExpect(jsonPath("$.refundAmount").value(450000));
        assertThat((String) jdbc.sql("SELECT note FROM checkout_settlements WHERE booking_id = ?").param(booking)
                .query(String.class).single()).contains("Chìa khóa tìm lại được một phần");
    }

    @Test
    void missingItemsOnCheckOut_422_accountant_403() throws Exception {
        checkOut(accountant, booking, body(Map.of(), null)).andExpect(status().isForbidden());
        checkOut(staff, booking, "{\"items\":[]}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_ITEMS"));
    }

    @Test
    void forcedCheckoutList_appearsAndDisappears() throws Exception {
        call(staff, "GET", "/admin/forced-checkouts", null).andExpect(jsonPath("$", hasSize(0)));
        jdbc.sql("UPDATE students SET academic_status = 'RESERVED' WHERE id = ?").param(student).update();
        call(staff, "GET", "/admin/forced-checkouts", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].id").value(booking))
                .andExpect(jsonPath("$[0].academicStatus").value("RESERVED"));
        checkOut(staff, booking, body(Map.of(), null)).andExpect(status().isOk());
        call(staff, "GET", "/admin/forced-checkouts", null).andExpect(jsonPath("$", hasSize(0)));
    }

    /** Review I1: once the next-term booking is cancelled, its still-ALLOCATED application is not "staying". */
    @Test
    void nextTermBookingCancelledFirst_thenCheckOut_depositSettled() throws Exception {
        jdbc.sql("UPDATE students SET academic_status = 'RESERVED' WHERE id = ?").param(student).update();
        long app = jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', 'ALLOCATED', now(), now()) RETURNING id""")
                .params(student, spring, r4).query(Long.class).single();
        long next = booking(student, bed(room(r4, "102", Gender.MALE), "B1"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(app, next).update();
        clock.set(LAST_DAY);
        checkOut(staff, next, "{}").andExpect(status().isOk());
        assertThat(bookingStatus(next)).isEqualTo("CANCELLED");
        assertThat(depositStatus()).isEqualTo("HELD"); // the Fall booking is still live
        checkOut(staff, booking, body(Map.of(), null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.continuing").value(false)).andExpect(jsonPath("$.refundAmount").value(500000));
        assertThat(depositStatus()).isEqualTo("SETTLED");
    }

    @Test
    void forcedLeaveOfAnAssignedBooking_cancelled_fullDepositBack() throws Exception {
        long dropped = student("SE180009", Gender.MALE, "DROPPED");
        heldDeposit(dropped);
        long assigned = booking(dropped, bed(room(r4, "103", Gender.MALE), "B1"), spring, "ASSIGNED");
        // the dropped student's login is locked, records and refunds are still made
        jdbc.sql("UPDATE users SET enabled = FALSE WHERE student_id = ?").param(dropped).update();
        checkOut(staff, assigned, "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.refundAmount").value(500000))
                .andExpect(jsonPath("$.roomRefundAmount").value(1500000)); // whole term × 50%
        assertThat(bookingStatus(assigned)).isEqualTo("CANCELLED");
        assertThat(jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(dropped).query(String.class).single())
                .isEqualTo("SETTLED");
        assertThat(refunds(dropped)).extracting(r -> r.get("kind")).containsExactly("ROOM_FEE", "DEPOSIT");

        // an ASSIGNED booking of a student still studying is not a forced leave
        long active = booking(student("SE180010", Gender.MALE), bed(room(r4, "104", Gender.MALE), "B1"), spring, "ASSIGNED");
        checkOut(staff, active, "{}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }
}
