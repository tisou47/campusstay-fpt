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
