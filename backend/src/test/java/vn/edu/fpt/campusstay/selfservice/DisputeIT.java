package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 14 spec 4: disputes by the leaver or a roommate, and the manager's final decision that settles at once. */
class DisputeIT extends DamageTestBase {

    static final String REASON = "Điều hòa đã yếu từ khi tôi vào ở";

    @Autowired JobRunner jobs;

    long charge;

    @BeforeEach
    void charged() throws Exception {
        aLeavesWithBrokenAirCon();
        charge = jdbc.sql("SELECT id FROM damage_charges").query(Long.class).single();
    }

    ResultActions dispute(long student, long booking, String reason) throws Exception {
        return call(token(student), "POST", "/me/bookings/" + booking + "/settlement/dispute",
                "{\"reason\":\"" + reason + "\"}");
    }

    ResultActions decide(String token, String action, Long amount) throws Exception {
        return call(token, "POST", "/admin/bookings/" + ba + "/dispute/decision",
                "{\"charges\":[{\"chargeId\":%d,\"action\":\"%s\",\"amount\":%s,\"reason\":\"Đã xem ảnh hai biên bản\"}]}"
                        .formatted(charge, action, amount == null ? "null" : amount.toString()));
    }

    String chargeStatus() {
        return jdbc.sql("SELECT status FROM damage_charges WHERE id = ?").param(charge).query(String.class).single();
    }

    // ---------------------------------------------------------------- Task 5: disputes

    // R5: TC-037
    @Test
    void leaverDisputes() throws Exception {
        dispute(a, ba, REASON).andExpect(status().isCreated()).andExpect(jsonPath("$[0].reviewBookingId").value(ba));
        assertThat(chargeStatus()).isEqualTo("DISPUTED");
        assertThat(jdbc.sql("SELECT status FROM staff_tasks WHERE type = 'DISPUTE' AND booking_id = ?").param(ba)
                .query(String.class).single()).isEqualTo("OPEN");
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'DISPUTE'").query(String.class).single())
                .isEqualTo(REASON);
        assertThat(count("SELECT count(*) FROM checkout_reviews WHERE disputed_at IS NOT NULL")).isEqualTo(1);
        call(token(a), "GET", "/me/bookings/" + ba + "/settlement", null).andExpect(jsonPath("$.disputedAt", notNullValue()));
    }

    // R5: TC-199
    @Test
    void roommateDisputesSharedCharge() throws Exception {
        dispute(b, bb, REASON).andExpect(status().isCreated()).andExpect(jsonPath("$[0].reviewBookingId").value(ba));
        assertThat(jdbc.sql("SELECT review_booking_id || ':' || booking_id FROM settlement_disputes").query(String.class).single())
                .isEqualTo(ba + ":" + bb);
        assertThat(chargeStatus()).isEqualTo("DISPUTED");
        dispute(a, ba, REASON).andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'DISPUTE'")).isEqualTo(1);
    }

    @Test
    void roommateWithoutShareRejected() throws Exception {
        long e = student("SE140009", Gender.MALE);
        long be = booking(e, bed(room(r4, "102", Gender.MALE), "B1"), fall, "CHECKED_IN");
        dispute(e, be, REASON).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    // R5: TC-038
    @Test
    void shortReasonRejected() throws Exception {
        dispute(a, ba, "x".repeat(19)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("REASON_TOO_SHORT"));
        dispute(a, ba, "  " + "x".repeat(20) + "  ").andExpect(status().isCreated());
    }

    // R5: TC-040
    @Test
    void afterDeadlineRejected() throws Exception {
        clock.set(DEC_11.plus(Duration.ofHours(72)).minusSeconds(1));
        dispute(b, bb, REASON).andExpect(status().isCreated());
        clock.set(DEC_11.plus(Duration.ofHours(72)));
        dispute(a, ba, REASON).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DISPUTE_CLOSED"));
    }

    // R5: TC-041
    @Test
    void secondDisputeRejected() throws Exception {
        dispute(a, ba, REASON).andExpect(status().isCreated());
        dispute(a, ba, REASON).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DISPUTE_ALREADY_OPEN"));
    }

    /** Final review 1: an open dispute on one check-out does not block disputing a later one. */
    @Test
    void roommateDisputesLaterChargeToo() throws Exception {
        dispute(c, bc, REASON).andExpect(status().isCreated());
        selfCheckOut(b, bb, Map.of("CEILING_LIGHT", "MISSING"));
        confirm(bb, Map.of("CEILING_LIGHT", "MISSING"));
        dispute(c, bc, REASON).andExpect(status().isCreated())
                .andExpect(jsonPath("$[*].reviewBookingId", contains((int) bb)));
        assertThat(count("SELECT count(*) FROM settlement_disputes WHERE booking_id = " + bc)).isEqualTo(2);
    }

    /** Final review 2: a leaver who also holds a share of another check-out disputes both. */
    @Test
    void leaverDisputesShareOnOtherCheckout() throws Exception {
        selfCheckOut(b, bb, Map.of());
        confirm(bb, Map.of());
        dispute(b, bb, REASON).andExpect(status().isCreated())
                .andExpect(jsonPath("$[*].reviewBookingId", containsInAnyOrder((int) ba, (int) bb)));
        assertThat(chargeStatus()).isEqualTo("DISPUTED");
    }

    /** Final review 3: a dispute with no charge is decided with an empty list and keeps the hand-set damage. */
    @Test
    void disputeWithoutChargesDecided() throws Exception {
        selfCheckOut(b, bb, Map.of());
        confirm(bb, Map.of());
        jdbc.sql("UPDATE checkout_reviews SET legacy_damage = TRUE, damage_amount = 50000, damage_reason = 'Vết bẩn tường' WHERE booking_id = ?")
                .param(bb).update();
        dispute(b, bb, REASON).andExpect(status().isCreated());
        call(manager, "POST", "/admin/bookings/" + bb + "/dispute/decision", "{\"charges\":[]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(50000))
                .andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"));
    }

    // R5: TC-042
    @Test
    void otherStudentsBooking404() throws Exception {
        dispute(b, ba, REASON).andExpect(status().isNotFound());
    }

    /** Review focus 2: a disputed booking is never settled by the 72-hour job. */
    @Test
    void disputedNotAutoSettled() throws Exception {
        dispute(b, bb, REASON).andExpect(status().isCreated());
        clock.set(DEC_11.plus(Duration.ofHours(80)));
        jobs.tick(clock.instant(), true);
        assertThat(bookingStatus(ba)).isEqualTo("CHECKOUT_REVIEW");
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isZero();
    }

    // R5: TC-181
    @Test
    void acceptBlockedWhileDisputed() throws Exception {
        dispute(b, bb, REASON).andExpect(status().isCreated());
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DISPUTE_OPEN"));
    }

    // ---------------------------------------------------------------- Task 6: decision

    /** The leaver's overstay is their own debt: roommates told of the decision do not read it. */
    @Test
    void roommatesAreNotToldTheOverstay() throws Exception {
        dispute(a, ba, REASON).andExpect(status().isCreated());
        call(manager, "POST", "/admin/bookings/" + ba + "/dispute/decision",
                "{\"charges\":[{\"chargeId\":%d,\"action\":\"KEEP\",\"reason\":\"Đúng\"}],\"overstay\":{\"action\":\"KEEP\",\"reason\":\"Đúng\"}}"
                        .formatted(charge)).andExpect(status().isOk());
        String told = "SELECT body FROM notifications WHERE title = 'Kết quả khiếu nại' AND student_id = ?";
        assertThat(jdbc.sql(told).param(a).query(String.class).single()).contains("AIR_CON", "Tiền ở quá hạn");
        assertThat(jdbc.sql(told).param(b).query(String.class).single()).contains("AIR_CON").doesNotContain("quá hạn");
    }

    // R5: TC-201
    @Test
    void waiveSettlesAtOnce() throws Exception {
        dispute(a, ba, REASON).andExpect(status().isCreated());
        decide(manager, "WAIVE", null).andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(0))
                .andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"));
        assertThat(bookingStatus(ba)).isEqualTo("CHECKED_OUT");
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isEqualTo(1);
        assertThat(chargeStatus()).isEqualTo("WAIVED");
        call(token(a), "GET", "/me/bookings/" + ba + "/settlement", null).andExpect(jsonPath("$.waivedItems[0]").value("AIR_CON"));
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'DAMAGE'")).isZero();
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE action IN ('DISPUTE_DECISION', 'SETTLEMENT') ORDER BY id")
                .query(String.class).list()).containsExactly("DISPUTE_DECISION", "SETTLEMENT");
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'SETTLEMENT'").query(String.class).single())
                .isEqualTo("DISPUTE_DECIDED");
        assertThat(jdbc.sql("SELECT status FROM staff_tasks WHERE type = 'DISPUTE'").query(String.class).single())
                .isEqualTo("DONE");
        assertThat(count("SELECT count(*) FROM settlement_disputes WHERE decided_at IS NULL")).isZero();
        for (long s : new long[] {a, b, c}) {
            assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Kết quả khiếu nại'", s))
                    .isEqualTo(1);
        }
    }

    // R5: TC-200
    @Test
    void keepKeepsAmounts() throws Exception {
        dispute(b, bb, REASON).andExpect(status().isCreated());
        decide(manager, "KEEP", null).andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(2667000));
        assertThat(jdbc.sql("SELECT amount FROM invoices WHERE student_id = ? AND kind = 'DAMAGE'").param(b)
                .query(Long.class).single()).isEqualTo(2_667_000);
        assertThat(chargeStatus()).isEqualTo("ISSUED");
        assertThat(jdbc.sql("SELECT decision_reason FROM damage_charges").query(String.class).single())
                .isEqualTo("Đã xem ảnh hai biên bản");
    }

    /** The clerk's hand-set damage of the leaver (slice 13), as if set when confirming. */
    void handSetDamage(long amount) {
        jdbc.sql("UPDATE checkout_reviews SET damage_amount = ?, damage_reason = 'Giảm do đồ cũ' WHERE booking_id = ?")
                .params(amount, ba).update();
    }

    // R5: TC-086
    @Test
    void keepLeavesHandSetDamage() throws Exception {
        handSetDamage(1_000_000);
        dispute(b, bb, REASON).andExpect(status().isCreated());
        decide(manager, "KEEP", null).andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(1000000))
                .andExpect(jsonPath("$.damageInvoiceAmount").value(1000000));
    }

    @Test
    void reduceOfLeaverShareDropsHandSetDamage() throws Exception {
        handSetDamage(1_000_000);
        dispute(b, bb, REASON).andExpect(status().isCreated());
        decide(manager, "REDUCE", 6_000_000L).andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(2000000));
    }

    // R5: TC-085
    @Test
    void reduceResplits() throws Exception {
        dispute(b, bb, REASON).andExpect(status().isCreated());
        decide(manager, "REDUCE", 6_000_000L).andExpect(status().isOk()).andExpect(jsonPath("$.damageAmount").value(2000000))
                .andExpect(jsonPath("$.damageInvoiceAmount").value(2000000));
        assertThat(shares("AIR_CON")).containsExactly(ba + ":2000000", bb + ":2000000", bc + ":2000000");
        decide(manager, "REDUCE", 6_000_000L).andExpect(status().isConflict());
    }

    // R5: TC-089
    @Test
    void reduceMustReduce() throws Exception {
        dispute(b, bb, REASON).andExpect(status().isCreated());
        decide(manager, "REDUCE", 8_000_000L).andExpect(status().isUnprocessableContent());
        decide(manager, "REDUCE", null).andExpect(status().isUnprocessableContent());
        assertThat(bookingStatus(ba)).isEqualTo("CHECKOUT_REVIEW");
    }

    // R5: TC-090
    @Test
    void missingDecisionRejected() throws Exception {
        dispute(a, ba, REASON).andExpect(status().isCreated());
        call(manager, "POST", "/admin/bookings/" + ba + "/dispute/decision", "{\"charges\":[]}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DECISION_MISSING"));
    }

    @Test
    void decisionWithoutDisputeRejected() throws Exception {
        decide(manager, "KEEP", null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    // R5: TC-203
    @Test
    void secondDecisionRejected() throws Exception {
        dispute(a, ba, REASON).andExpect(status().isCreated());
        decide(manager, "KEEP", null).andExpect(status().isOk());
        decide(manager, "WAIVE", null).andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isEqualTo(1);
    }

    // R5: TC-091
    @Test
    void staffCannotDecide() throws Exception {
        dispute(a, ba, REASON).andExpect(status().isCreated());
        decide(staff, "WAIVE", null).andExpect(status().isForbidden());
    }

    @Test
    void detailHasHashes() throws Exception {
        dispute(b, bb, REASON).andExpect(status().isCreated());
        String photo = jdbc.sql("""
                        SELECT unnest(photo_paths) FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_OUT' LIMIT 1""")
                .param(ba).query(String.class).single();
        String sha = jdbc.sql("SELECT sha256 FROM uploaded_files WHERE id = CAST(? AS uuid)").param(photo).query(String.class).single();
        call(staff, "GET", "/admin/bookings/" + ba + "/dispute", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.review.checkOut.kind").value("CHECK_OUT"))
                .andExpect(jsonPath("$.charges[0].itemCode").value("AIR_CON"))
                .andExpect(jsonPath("$.disputes[0].reason").value(REASON))
                .andExpect(jsonPath("$.disputes[0].studentCode").value("SE140002"))
                .andExpect(jsonPath("$.photos['" + photo + "'].sha256").value(sha))
                .andExpect(jsonPath("$.photos['" + photo + "'].capturedAt", notNullValue()))
                .andExpect(jsonPath("$.disputes[*].bookingId", hasItem((int) bb)));
    }
}
