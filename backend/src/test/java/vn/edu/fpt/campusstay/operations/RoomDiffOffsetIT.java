package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.payment.PaymentService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Bugs 38 and 43 (BA 5.2 A): money owed back to a student first reduces their open ROOM_DIFF invoice; only the rest is
 * a cash refund. SPRING_2027 ACTIVE, 2027-01-04..2027-04-30 = 116 days; on 2027-03-01 60 days left. R4 3,000,000,
 * R2 4,200,000 → difference 1,200,000 × 60/116 = 620,689 → 620,000.
 */
class RoomDiffOffsetIT extends OperationsTestBase {

    static final Instant MARCH_1 = Instant.parse("2027-03-01T03:00:00Z");

    @Autowired PaymentService payments;

    long student;
    long onR4;
    long r4Room;
    long r2Room;

    @BeforeEach
    void checkedInOnR4() {
        jdbc.sql("UPDATE academic_terms SET status = 'ACTIVE' WHERE id = ?").param(spring).update();
        clock.set(MARCH_1);
        student = student("SE180001", Gender.MALE);
        r4Room = room(r4, "101", Gender.MALE);
        r2Room = room(r2, "201", Gender.MALE);
        onR4 = booking(student, bed(r4Room, "B1"), spring, "CHECKED_IN");
    }

    long transfer(long bookingId, long bedId, long expectedDiff) throws Exception {
        ResultActions r = call(manager, "POST", "/admin/bookings/" + bookingId + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(bedId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.diff").value(expectedDiff));
        return ((Number) read(r, "$.booking.id")).longValue();
    }

    Map<String, Object> roomDiff() {
        return jdbc.sql("SELECT id, code, amount, paid_amount, status, note FROM invoices WHERE kind = 'ROOM_DIFF'")
                .query().singleRow();
    }

    void pay(long amount) {
        payments.receive("DEMO", "T" + amount, BigDecimal.valueOf(amount), "SEVQR " + roomDiff().get("code"),
                clock.instant(), null);
    }

    @Test
    void upThenDownSameDay_noMoneyMoves() throws Exception {
        long onR2 = transfer(onR4, bed(r2Room, "B1"), 620_000);
        transfer(onR2, bed(r4Room, "B2"), -620_000);

        Map<String, Object> inv = roomDiff();
        assertThat(inv).containsEntry("status", "CANCELLED");
        assertThat(money(inv.get("amount"))).isZero();
        assertThat(jdbc.sql("SELECT amount FROM invoice_lines WHERE invoice_id = ?").param(inv.get("id"))
                .query(BigDecimal.class).single()).isZero();
        assertThat((String) inv.get("note")).contains("620.000");
        assertThat(refunds(student)).isEmpty();
    }

    /**
     * Bug 43. Leaving on 2027-03-30, 31 days left, at REFUND_PERCENT_LEAVE 50%: room refund at the R2 price
     * 4,200,000 × 31/116 × 50% = 561,206 → 561,000, all of it offset against the unpaid 620,000 → 59,000 still owed,
     * no cash back. By hand: 56 days R4 1,448,275 + 29 days R2 1,050,000 + half of 31 days R2 561,206 = 3,059,481
     * against 3,000,000 paid → about 59,000 owed.
     */
    @Test
    void upUnpaidThenLeaveEarly_refundOffsetsTheDiff() throws Exception {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.REFUND_PERCENT_VOLUNTARY, "50"); // tỷ lệ là cấu hình (lát 23); test giữ số của 50%
        long onR2 = transfer(onR4, bed(r2Room, "B1"), 620_000);
        clock.set(Instant.parse("2027-03-30T03:00:00Z"));
        String body = "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk());

        call(staff, "POST", "/admin/bookings/" + onR2 + "/check-out/preview", body).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomRefundAmount").value(0));
        assertThat(money(roomDiff().get("amount"))).isEqualByComparingTo("620000");

        checkOutAndSettle(onR2, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomRefundAmount").value(0));

        Map<String, Object> inv = roomDiff();
        assertThat(money(inv.get("amount"))).isEqualByComparingTo("59000");
        assertThat(inv).containsEntry("status", "UNPAID");
        assertThat(refunds(student)).noneMatch(f -> f.get("kind").equals("ROOM_FEE"));
    }

    /**
     * Review I1: with a held deposit 500,000 the preview must match the check-out. 561,000 offset → 59,000 left on the
     * invoice, paid from the deposit → 441,000 of the deposit back.
     */
    @Test
    void upUnpaidThenLeaveEarly_withDeposit_previewEqualsCheckOut() throws Exception {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.REFUND_PERCENT_VOLUNTARY, "50"); // tỷ lệ là cấu hình (lát 23); test giữ số của 50%
        jdbc.sql("INSERT INTO deposits (student_id, amount, status, created_at) VALUES (?, 500000, 'HELD', now())")
                .param(student).update();
        long onR2 = transfer(onR4, bed(r2Room, "B1"), 620_000);
        clock.set(Instant.parse("2027-03-30T03:00:00Z"));
        String body = "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk());

        for (boolean preview : new boolean[] {true, false}) {
            (preview ? call(staff, "POST", "/admin/bookings/" + onR2 + "/check-out/preview", body) : checkOutAndSettle(onR2, body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.roomRefundAmount").value(0))
                    .andExpect(jsonPath("$.unpaidUtilityAmount").value(59000))
                    .andExpect(jsonPath("$.refundAmount").value(441000));
        }
        assertThat(roomDiff()).containsEntry("status", "PAID");
    }

    @Test
    void upPayHalfThenDown_refundsOnlyWhatWasPaid() throws Exception {
        long onR2 = transfer(onR4, bed(r2Room, "B1"), 620_000);
        pay(310_000);
        transfer(onR2, bed(r4Room, "B2"), -620_000);

        Map<String, Object> inv = roomDiff();
        assertThat(inv).containsEntry("status", "PAID");
        assertThat(money(inv.get("amount"))).isEqualByComparingTo("310000");
        assertThat(money(inv.get("paid_amount"))).isEqualByComparingTo("310000");
        assertThat(refunds(student)).singleElement().satisfies(f -> {
            assertThat(f).containsEntry("kind", "ROOM_DIFF");
            assertThat(money(f.get("amount"))).isEqualByComparingTo("310000");
        });
    }
}
