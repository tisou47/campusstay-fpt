package vn.edu.fpt.campusstay.utility;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

/** Slice 13 plan #28 ({@code CheckoutHoldsBedIT.utilityNightsUntilCheckOut}): nights run to the check-out date. */
class CheckoutNightsIT extends OperationsTestBase {

    @Autowired UtilityLoader loader;

    @ParameterizedTest
    @ValueSource(strings = {"CHECKOUT_PENDING", "CHECKOUT_REVIEW"})
    void utilityNightsUntilCheckOut(String status) {
        long room = room(r4, "101", Gender.MALE);
        long id = booking(student("SE130001", Gender.MALE), bed(room, "B1"), fall, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET status = ?, check_in_date = ?, check_out_date = ? WHERE id = ?")
                .params(status, LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-11"), id).update();
        assertThat(loader.nightsByRoom(YearMonth.of(2026, 11))).containsEntry(room, 10L);
    }
}
