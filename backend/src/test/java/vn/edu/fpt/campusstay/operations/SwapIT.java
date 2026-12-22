package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 2026-12-22 doi-phong §5.2: two students of equally priced rooms take each other's bed, both or neither. */
class SwapIT extends OperationsTestBase {
    static final Instant MARCH_1 = Instant.parse("2027-03-01T03:00:00Z");

    @Autowired StayService stays;
    @Autowired TransactionTemplate tx;

    long room101;
    long room102;
    long a;
    long b;

    @BeforeEach
    void twoRooms() {
        jdbc.sql("UPDATE academic_terms SET status = 'ACTIVE' WHERE id = ?").param(spring).update();
        clock.set(MARCH_1);
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
        a = booking(student("SE180001", Gender.MALE), bed(room101, "B1"), spring, "CHECKED_IN");
        b = booking(student("SE180002", Gender.MALE), bed(room102, "B2"), spring, "CHECKED_IN");
    }

    @Test
    void swapsBedsAtomically() {
        StayService.SwapResult r = stays.swap(a, b, "Đơn DP-000001");

        assertThat(bookingStatus(a)).isEqualTo("TRANSFERRED");
        assertThat(bookingStatus(b)).isEqualTo("TRANSFERRED");
        assertThat(count("SELECT count(*) FROM bookings WHERE id IN (?, ?) AND check_out_date = DATE '2027-03-01'", a, b)).isEqualTo(2);
        assertThat(r.first().studentCode()).isEqualTo("SE180001");
        assertThat(r.first().bedSpaceId()).isEqualTo(bed(room102, "B2"));
        assertThat(r.first().previousBookingId()).isEqualTo(a);
        assertThat(r.first().status()).isEqualTo("CHECKED_IN");
        assertThat(r.first().checkInDate()).hasToString("2027-03-01");
        assertThat(r.first().note()).isEqualTo("Đơn DP-000001");
        assertThat(r.second().studentCode()).isEqualTo("SE180002");
        assertThat(r.second().bedSpaceId()).isEqualTo(bed(room101, "B1"));
        assertThat(r.second().previousBookingId()).isEqualTo(b);
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        for (long room : new long[]{room101, room102}) {
            assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'DOOR_CODE' AND status = 'OPEN' AND room_id = ?", room))
                    .isEqualTo(1);
        }
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'ROOM_SWAP'")).isEqualTo(2);
    }

    @Test
    void newBookingsOweACheckInReport() {
        checkInRecord(a);
        StayService.SwapResult r = stays.swap(a, b, "x");
        for (long id : new long[]{r.first().id(), r.second().id()}) {
            assertThat(jdbc.sql("SELECT checkin_report_due_at FROM bookings WHERE id = ?").param(id).query(Timestamp.class).single()
                    .toInstant()).isEqualTo(MARCH_1.plus(Duration.ofHours(24)));
        }
    }

    @Test
    void rejectsIneligiblePairs() {
        for (String s : new String[]{"ASSIGNED", "OVERSTAY"}) {
            jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(s, b).update();
            refused("INVALID_STATE", a, b);
        }
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN' WHERE id = ?").param(b).update();

        refused("SWAP_NOT_ALLOWED", a, booking(student("SE180003", Gender.MALE), bed(room101, "B2"), spring, "CHECKED_IN"));
        refused("SWAP_NOT_ALLOWED", a, booking(student("SE180004", Gender.MALE), bed(room102, "B4"), fall, "CHECKED_IN"));
        long female = room(r4, "301", Gender.FEMALE);
        refused("SWAP_NOT_ALLOWED", a, booking(student("SE180005", Gender.FEMALE), bed(female, "B1"), spring, "CHECKED_IN"));
        long pricier = room(r2, "201", Gender.MALE);
        refused("SWAP_NOT_ALLOWED", a, booking(student("SE180006", Gender.MALE), bed(pricier, "B1"), spring, "CHECKED_IN"));

        jdbc.sql("UPDATE academic_terms SET status = 'CLOSED' WHERE id = ?").param(spring).update();
        refused("TERM_NOT_OPEN", a, b);
    }

    @Test
    void differentTypesWithEqualPriceMaySwap() {
        long c = booking(student("SE180003", Gender.MALE), bed(room(r2, "201", Gender.MALE), "B1"), spring, "CHECKED_IN");
        jdbc.sql("DELETE FROM term_room_prices WHERE term_id = ? AND room_type_id = ?").params(spring, r2).update();
        refused("SWAP_NOT_ALLOWED", a, c);
        price(spring, r2, jdbc.sql("SELECT price FROM term_room_prices WHERE term_id = ? AND room_type_id = ?").params(spring, r4)
                .query(java.math.BigDecimal.class).single().longValueExact());
        assertThat(stays.swap(a, c, "x").first().roomNumber()).isEqualTo("201");
    }

    @Test
    void swapFailureLeavesBothUntouched() {
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            stays.swap(a, b, "x");
            throw new IllegalStateException("hỏng giữa chừng");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(bookingStatus(a)).isEqualTo("CHECKED_IN");
        assertThat(bookingStatus(b)).isEqualTo("CHECKED_IN");
        assertThat(count("SELECT count(*) FROM bookings")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM staff_tasks")).isZero();
    }

    @Test
    void typeDiffsMatchTransferTargets() {
        long r2Room = room(r2, "201", Gender.MALE);
        room(roomType("R9", 1), "901", Gender.FEMALE); // no room of his gender: not offered
        Map<Long, java.math.BigDecimal> diffs = stays.typeDiffs(a).stream()
                .collect(java.util.stream.Collectors.toMap(StayService.TypeDiff::roomTypeId, StayService.TypeDiff::diff));
        assertThat(diffs).containsOnlyKeys(r4, r2);
        assertThat(diffs.get(r4)).isZero();
        assertThat(diffs.get(r2)).isEqualByComparingTo("620000").isEqualByComparingTo(stays.transferTargets(a).stream()
                .filter(t -> t.bedSpaceId() == bed(r2Room, "B1")).findFirst().orElseThrow().diff());
    }

    private void refused(String code, long first, long second) {
        assertThatThrownBy(() -> stays.swap(first, second, "x"))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.code()).isEqualTo(code));
        assertThat(bookingStatus(first)).isEqualTo("CHECKED_IN");
    }
}
