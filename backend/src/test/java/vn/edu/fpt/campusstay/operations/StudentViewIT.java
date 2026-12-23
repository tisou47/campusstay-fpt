package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec §11 student page, test 14 (records are the student's own), plus the staff lists "Đang ở" and "Sắp no-show". */
class StudentViewIT extends OperationsTestBase {

    long record(long bookingId) {
        return jdbc.sql("""
                        INSERT INTO inspection_records (booking_id, kind, items, created_at)
                        VALUES (?, 'CHECK_IN', '[{"code":"CURTAIN","name":"Rèm","condition":"OK","damagePrice":400000}]', now())
                        RETURNING id""").param(bookingId).query(Long.class).single();
    }

    @Test
    void studentSeesOwnRecordsRefundsAndHistory_notOthers() throws Exception {
        long me = student("SE180001", Gender.MALE);
        long other = student("SE180002", Gender.MALE);
        long room = room(r4, "101", Gender.MALE);
        long r2Room = room(r2, "201", Gender.MALE);
        long old = booking(me, bed(room, "B1"), fall, "TRANSFERRED");
        long mine = booking(me, bed(r2Room, "B1"), fall, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ?, note = 'Phòng cũ ồn', check_in_date = '2026-11-02' WHERE id = ?")
                .params(old, mine).update();
        long theirs = booking(other, bed(room, "B2"), fall, "CHECKED_IN");
        long myRecord = record(mine);
        long theirRecord = record(theirs);
        jdbc.sql("INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at) VALUES (?, ?, 'ROOM_DIFF', 620000, 'Chênh lệch', now())")
                .params(me, mine).update();
        String token = token(me);

        call(token, "GET", "/me/inspections", null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(myRecord));
        call(token, "GET", "/me/inspections/" + myRecord, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Rèm"));
        call(token, "GET", "/me/inspections/" + theirRecord, null).andExpect(status().isNotFound());
        call(token, "GET", "/me/refunds", null).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].kind").value("ROOM_DIFF")).andExpect(jsonPath("$[0].amount").value(620000));
        call(token, "GET", "/me/room?termId=" + fall, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CHECKED_IN"))
                .andExpect(jsonPath("$.checkInDate").value("2026-11-02"))
                .andExpect(jsonPath("$.history", hasSize(2)))
                .andExpect(jsonPath("$.history[0].status").value("TRANSFERRED"))
                .andExpect(jsonPath("$.history[1].note").value("Phòng cũ ồn"));
        // staff cannot use the student endpoints
        call(staff, "GET", "/me/inspections", null).andExpect(status().isForbidden());
    }

    /** Renewing in November must not hide the room the student still lives in: reporting a repair needs it. */
    @ParameterizedTest
    @ValueSource(strings = {"CHECKED_IN", "OVERSTAY"})
    void renewed_stillSeesTheRoomLivedInNow(String living) throws Exception {
        long me = student("SE180001", Gender.MALE);
        long bed = bed(room(r4, "101", Gender.MALE), "B1");
        booking(me, bed, fall, living);
        long next = booking(me, bed, spring, "ASSIGNED");
        String token = token(me);

        call(token, "GET", "/me/room", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.termId").value(fall)).andExpect(jsonPath("$.bookingStatus").value(living));

        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN' WHERE id = ?").param(next).update();
        call(token, "GET", "/me/room", null).andExpect(jsonPath("$.termId").value(spring));
    }

    @Test
    void leftTheOldRoom_seesTheNextOne() throws Exception {
        long me = student("SE180001", Gender.MALE);
        long bed = bed(room(r4, "101", Gender.MALE), "B1");
        long old = booking(me, bed, fall, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_PENDING' WHERE id = ?").param(old).update();
        booking(me, bed, spring, "ASSIGNED");

        call(token(me), "GET", "/me/room", null).andExpect(jsonPath("$.termId").value(spring))
                .andExpect(jsonPath("$.bookingStatus").value("ASSIGNED"));
    }

    @Test
    void staffLists_termBookingsByStatus_andUpcomingNoShows() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        booking(student("SE180001", Gender.MALE), bed(room, "B1"), spring, "ASSIGNED");
        booking(student("SE180002", Gender.MALE), bed(room, "B2"), spring, "CHECKED_IN");
        booking(student("SE180003", Gender.MALE), bed(room, "B3"), spring, "CANCELLED");
        call(staff, "GET", "/admin/terms/" + spring + "/bookings", null).andExpect(jsonPath("$", hasSize(3)));
        call(staff, "GET", "/admin/terms/" + spring + "/bookings?status=ASSIGNED", null)
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].studentCode").value("SE180001"));
        clock.set(Instant.parse("2027-01-10T03:00:00Z"));
        call(staff, "GET", "/admin/upcoming-no-shows", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].booking.studentCode").value("SE180001"))
                .andExpect(jsonPath("$[0].deadline").value("2027-01-18"));
    }
}
