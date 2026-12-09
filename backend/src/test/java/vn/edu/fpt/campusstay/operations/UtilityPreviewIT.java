package vn.edu.fpt.campusstay.operations;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 8 §4–§5 preview, tests 4 (integration), 5, 6 (missing readings), 9, 13. Month: November 2026. */
class UtilityPreviewIT extends UtilityTestBase {

    long room101;
    long room102;

    @BeforeEach
    void setUp() {
        quota(r4, 50, 4);
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
    }

    long nightsOf(long periodId, long bookingId) {
        return count("SELECT nights FROM utility_shares WHERE period_id = ? AND booking_id = ?", periodId, bookingId);
    }

    long roomTotal(long periodId, long roomId) {
        return count("SELECT total::bigint FROM utility_room_results WHERE period_id = ? AND room_id = ?", periodId, roomId);
    }

    @Test
    void fourFullMonth_handExample() throws Exception {
        for (int i = 1; i <= 4; i++) {
            stay(student("SE18000" + i, Gender.MALE), bed(room101, "B" + i), fall, "2026-09-07", null);
        }
        long p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1260, 100, 116);
        preview(accountant, p).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PREVIEWED"))
                .andExpect(jsonPath("$.totalAmount").value(210000))
                .andExpect(jsonPath("$.roomsOver").value(1))
                .andExpect(jsonPath("$.invoiceCount").value(4));
        call(accountant, "GET", PERIODS + "/" + p + "/rooms", null)
                .andExpect(jsonPath("$[0].elecQuota").value(200.0)).andExpect(jsonPath("$[0].elecExcess").value(60.0))
                .andExpect(jsonPath("$[0].total").value(210000)).andExpect(jsonPath("$[0].totalNights").value(120));
        call(accountant, "GET", PERIODS + "/" + p + "/shares?roomId=" + room101, null)
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[*].amount").value(contains(52500, 52500, 52500, 52500)))
                .andExpect(jsonPath("$[0].nights").value(30));
    }

    @Test
    void transferOn15_nightsSplitBetweenRooms() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long old = stay(s, bed(room101, "B1"), fall, "2026-09-07", null);
        stay(student("SE180002", Gender.MALE), bed(room102, "B1"), fall, "2026-09-07", null);
        clock.set(Instant.parse("2026-11-15T03:00:00Z"));
        long moved = ((Number) read(call(manager, "POST", "/admin/bookings/" + old + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(bed(room102, "B2"))).andExpect(status().isOk()),
                "$.booking.id")).longValue();
        clock.set(NOW);
        long p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1100, 100, 110);
        reading(p, room102, 1000, 1100, 100, 110);
        preview(accountant, p).andExpect(status().isOk());
        assertThat(nightsOf(p, old)).isEqualTo(14);
        assertThat(nightsOf(p, moved)).isEqualTo(16);
        assertThat(count("SELECT total_nights FROM utility_room_results WHERE period_id = ? AND room_id = ?", p, room102))
                .isEqualTo(46);
    }

    @Test
    void checkIn10_checkOut20_tenNights() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long b = booking(s, bed(room101, "B1"), fall, "ASSIGNED");
        clock.set(Instant.parse("2026-11-10T03:00:00Z"));
        checkIn(staff, b, allOk(), null).andExpect(status().isOk());
        clock.set(Instant.parse("2026-11-20T03:00:00Z"));
        call(staff, "POST", "/admin/bookings/" + b + "/check-out", "{\"items\":%s,\"photoIds\":[]}".formatted(allOk()))
                .andExpect(status().isOk());
        clock.set(NOW);
        long p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1100, 100, 110);
        preview(accountant, p).andExpect(status().isOk());
        assertThat(nightsOf(p, b)).isEqualTo(10);
    }

    @Test
    void noShowAndAssigned_zeroNights_roomNotRequired() throws Exception {
        booking(student("SE180001", Gender.MALE), bed(room101, "B1"), fall, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET status = 'NO_SHOW'").update();
        booking(student("SE180002", Gender.MALE), bed(room101, "B2"), fall, "ASSIGNED");
        long p = period("2026-11", "OPEN");
        preview(accountant, p).andExpect(status().isOk()).andExpect(jsonPath("$.invoiceCount").value(0));
        call(staff, "GET", PERIODS + "/" + p + "/readings?buildingId=" + buildingA, null)
                .andExpect(jsonPath("$[0].required").value(false)).andExpect(jsonPath("$[0].nights").value(0));
        assertThat(count("SELECT count(*) FROM utility_shares")).isZero();
    }

    @Test
    void rolloverAcrossTerms_continuousNights() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long old = stay(s, bed(room101, "B1"), fall, "2026-09-07", "2026-12-31");
        long renewed = jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date, previous_booking_id)
                        VALUES (?, ?, ?, 'CHECKED_IN', '2027-01-04', ?) RETURNING id""")
                .params(s, bed(room101, "B1"), spring, old).query(Long.class).single();
        long dec = period("2026-12", "OPEN");
        reading(dec, room101, 1000, 1100, 100, 110);
        preview(accountant, dec).andExpect(status().isOk());
        assertThat(nightsOf(dec, old)).isEqualTo(31);
        long jan = period("2027-01", "OPEN");
        reading(jan, room101, 1100, 1200, 110, 120);
        preview(accountant, jan).andExpect(status().isOk());
        assertThat(nightsOf(jan, old)).isEqualTo(3);
        assertThat(nightsOf(jan, renewed)).isEqualTo(28);
        assertThat(count("SELECT total_nights FROM utility_room_results WHERE period_id = ?", jan)).isEqualTo(31);
    }

    @Test
    void renewerCheckedOutEarlyByHand_nightsStopAtCheckOut() throws Exception {
        // Review I-2: only a rollover check-out (on the term's last day) runs on to the successor's check-in.
        long s = student("SE180001", Gender.MALE);
        long old = stay(s, bed(room101, "B1"), fall, "2026-09-07", "2026-12-20");
        jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date, previous_booking_id)
                        VALUES (?, ?, ?, 'CHECKED_IN', '2027-01-04', ?)""")
                .params(s, bed(room101, "B1"), spring, old).update();
        long dec = period("2026-12", "OPEN");
        reading(dec, room101, 1000, 1100, 100, 110);
        preview(accountant, dec).andExpect(status().isOk());
        assertThat(nightsOf(dec, old)).isEqualTo(19);
    }

    @Test
    void twoOfFourBeds_quotaIsTwoShares() throws Exception {
        stay(student("SE180001", Gender.MALE), bed(room101, "B1"), fall, "2026-09-07", null);
        stay(student("SE180002", Gender.MALE), bed(room101, "B2"), fall, "2026-09-07", null);
        long p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1150, 100, 108);
        preview(accountant, p).andExpect(status().isOk());
        call(accountant, "GET", PERIODS + "/" + p + "/rooms", null)
                .andExpect(jsonPath("$[0].elecQuota").value(100.0)).andExpect(jsonPath("$[0].waterQuota").value(8.0))
                .andExpect(jsonPath("$[0].total").value(175000));
    }

    @Test
    void missingReading_422WithList() throws Exception {
        stay(student("SE180001", Gender.MALE), bed(room101, "B1"), fall, "2026-09-07", null);
        stay(student("SE180002", Gender.MALE), bed(room102, "B1"), fall, "2026-09-07", null);
        long p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1100, 100, 110);
        preview(accountant, p).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_READINGS"))
                .andExpect(jsonPath("$.details.rooms[*].roomNumber").value(contains("102")));
        assertThat(jdbc.sql("SELECT status FROM utility_periods WHERE id = ?").param(p).query(String.class).single())
                .isEqualTo("OPEN");
    }

    @Test
    void emptyRoomWithUsage_reportedNoInvoice() throws Exception {
        stay(student("SE180001", Gender.MALE), bed(room101, "B1"), fall, "2026-09-07", null);
        long p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1010, 100, 101);
        reading(p, room102, 500, 580, 50, 52);
        preview(accountant, p).andExpect(status().isOk())
                .andExpect(jsonPath("$.emptyRoomsWithUsage[*].roomNumber").value(contains("102")))
                .andExpect(jsonPath("$.invoiceCount").value(0));
        assertThat(count("SELECT count(*) FROM utility_shares WHERE room_id = ?", room102)).isZero();
    }

    @Test
    void previewTwice_replacesShares() throws Exception {
        stay(student("SE180001", Gender.MALE), bed(room101, "B1"), fall, "2026-09-07", null);
        long p = period("2026-11", "OPEN");
        reading(p, room101, 1000, 1100, 100, 110);
        preview(accountant, p).andExpect(status().isOk());
        jdbc.sql("UPDATE meter_readings SET elec_curr = 1200").update();
        preview(accountant, p).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM utility_shares")).isEqualTo(1);
        assertThat(roomTotal(p, room101)).isEqualTo(150 * 3500L + 6 * 15000L);
    }

    @Test
    void staffPreview_403() throws Exception {
        long p = period("2026-11", "OPEN");
        preview(staff, p).andExpect(status().isForbidden());
        preview(manager, p).andExpect(status().isForbidden());
    }

    @Test
    void perf_300rooms6people_under3s() throws Exception {
        long r6 = roomType("R6", 6);
        quota(r6, 40, 4);
        jdbc.sql("""
                INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                SELECT ?, ?, 1, 'P' || n, 'MALE' FROM generate_series(1, 300) n""").params(buildingA, r6).update();
        jdbc.sql("""
                INSERT INTO bed_spaces (room_id, label) SELECT r.id, 'B' || n FROM rooms r
                CROSS JOIN generate_series(1, 6) n WHERE r.room_type_id = ?""").param(r6).update();
        jdbc.sql("""
                INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status)
                SELECT 'PF' || lpad(n::text, 6, '0'), 'pf' || n || '@fpt.edu.vn', 'Sinh viên ' || n, 'MALE', 'K18', 'SE', 'ACTIVE'
                FROM generate_series(1, 1800) n""").update();
        jdbc.sql("""
                INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date)
                SELECT s.id, b.id, ?, 'CHECKED_IN', DATE '2026-09-07' + (b.rn % 20)::int
                FROM (SELECT id, row_number() OVER (ORDER BY id) rn FROM students WHERE student_code LIKE 'PF%') s
                JOIN (SELECT bs.id, row_number() OVER (ORDER BY bs.id) rn FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id
                      WHERE r.room_type_id = ?) b ON b.rn = s.rn""").params(fall, r6).update();
        long p = period("2026-11", "OPEN");
        jdbc.sql("""
                INSERT INTO meter_readings (period_id, room_id, elec_prev, elec_curr, water_prev, water_curr, entered_at)
                SELECT ?, id, 1000, 1000 + 200 + id % 150, 100, 100 + 20 + id % 9, now() FROM rooms WHERE room_type_id = ?""")
                .params(p, r6).update();
        preview(accountant, p).andExpect(status().isOk());
        long start = System.nanoTime();
        String body = preview(accountant, p).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertThat(ms).as("preview took %d ms", ms).isLessThan(3000);
        assertThat(count("SELECT count(*) FROM utility_shares WHERE period_id = ?", p)).isEqualTo(1800);
        assertThat(((Number) JsonPath.read(body, "$.invoiceCount")).longValue()).isGreaterThan(0);
        // Every room: the shares add up to the room total.
        assertThat(count("""
                SELECT count(*) FROM utility_room_results rr WHERE rr.period_id = ?
                  AND rr.total <> (SELECT coalesce(sum(amount), 0) FROM utility_shares sh
                                   WHERE sh.period_id = rr.period_id AND sh.room_id = rr.room_id)""", p)).isZero();
    }
}
