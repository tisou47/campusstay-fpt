package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec đợt 2 §4.3, §4.5. SPRING_2027 is 04/01–30/04 (116 days); the second round moves in on 25/01, 95 days before the
 * end, so R4 (3,000,000) costs P = 2,456,000. The last day to check in is 18/01 for round 1 and 08/02 for round 2.
 */
class Round2StayIT extends OperationsTestBase {

    static final LocalDate MOVE_IN = LocalDate.parse("2027-01-25");

    @Autowired JobRunner jobs;

    long student;
    long room;

    @BeforeEach
    void setUp() {
        student = student("SE180001", Gender.MALE);
        room = room(r4, "101", Gender.MALE);
    }

    void day(String date) {
        clock.set(Instant.parse(date + "T03:00:00Z"));
    }

    void tickAt(String date) {
        day(date);
        jobs.tick(clock.instant(), true);
    }

    long application(long studentId, LocalDate moveInOn, String status) {
        return jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, move_in_on, hold_expires_at, paid_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', ?, ?, now(), now(), now()) RETURNING id""")
                .params(studentId, spring, r4, status, moveInOn).query(Long.class).single();
    }

    /** A booking of the given round: {@code moveInOn} null is round 1. */
    long stay(long studentId, String bed, LocalDate moveInOn, String status) {
        long b = booking(studentId, bed(room, bed), spring, status);
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(application(studentId, moveInOn, "ALLOCATED"), b).update();
        return b;
    }

    LocalDate holdUntil(long bookingId) {
        return jdbc.sql("SELECT hold_until FROM bookings WHERE id = ?").param(bookingId)
                .query((rs, i) -> rs.getObject(1, LocalDate.class)).list().getFirst();
    }

    long bookingOf(long app) {
        return jdbc.sql("SELECT id FROM bookings WHERE application_id = ?").param(app).query(Long.class).single();
    }

    @Test
    void checkInOpensBeforeTheMoveInDay() throws Exception {
        long b = stay(student, "B1", MOVE_IN, "ASSIGNED");
        day("2027-01-21");
        call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].moveInOn").value("2027-01-25"))
                .andExpect(jsonPath("$[0].checkInFrom").value("2027-01-22")).andExpect(jsonPath("$[0].checkInAllowed").value(false))
                .andExpect(jsonPath("$[0].checkInDeadline").value("2027-02-08"));
        checkIn(staff, b, allOk(), null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TOO_EARLY"));
        day("2027-01-22");
        checkIn(staff, b, allOk(), null).andExpect(status().isOk()).andExpect(jsonPath("$.moveInOn").value("2027-01-25"));
        call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].checkInDeadline").isEmpty());
    }

    @Test
    void noShowCountsFromTheMoveInDay() throws Exception {
        long round2 = stay(student, "B1", MOVE_IN, "ASSIGNED");
        long first = stay(student("SE180002", Gender.MALE), "B2", null, "ASSIGNED");
        call(staff, "GET", "/admin/upcoming-no-shows", null).andExpect(jsonPath("$[0].booking.id").value(first))
                .andExpect(jsonPath("$[0].deadline").value("2027-01-18")).andExpect(jsonPath("$[1].deadline").value("2027-02-08"));
        tickAt("2027-01-19");
        assertThat(bookingStatus(first)).isEqualTo("NO_SHOW");
        assertThat(bookingStatus(round2)).isEqualTo("ASSIGNED");
        tickAt("2027-02-04");
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        tickAt("2027-02-05");
        tickAt("2027-02-08");
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
        assertThat(bookingStatus(round2)).isEqualTo("ASSIGNED");
        tickAt("2027-02-09");
        assertThat(bookingStatus(round2)).isEqualTo("NO_SHOW");
    }

    @Test
    void todoArrivals_countFromTheMoveInDay() throws Exception {
        stay(student, "B1", MOVE_IN, "ASSIGNED");
        day("2027-01-21");
        call(staff, "GET", "/dashboard/todo", null).andExpect(jsonPath("$[?(@.key == 'CHECK_IN_TODAY')].count").value(0));
        day("2027-01-22");
        call(staff, "GET", "/dashboard/todo", null).andExpect(jsonPath("$[?(@.key == 'CHECK_IN_TODAY')].count").value(1));
    }

    /** The term closes on 01/05 and no job looks at it after that: a bed given late is lost on the last day. */
    @Test
    void deadlineNeverPassesTheTermEnd() throws Exception {
        long app = application(student, null, "PAID_WAITING_ALLOCATION");
        day("2027-04-22");
        call(manager, "POST", "/admin/applications/" + app + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().is2xxSuccessful());
        call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].checkInDeadline").value("2027-04-29"))
                .andExpect(jsonPath("$[0].lateCheckIn.canRequest").value(false));
        tickAt("2027-04-29");
        assertThat(bookingStatus(bookingOf(app))).isEqualTo("ASSIGNED");
        tickAt("2027-05-02");
        assertThat(bookingStatus(bookingOf(app))).isEqualTo("NO_SHOW");
    }

    @Test
    void allocatedLate_getsFullDays() throws Exception {
        long byHand = application(student, null, "PAID_WAITING_ALLOCATION");
        day("2027-01-24");
        call(manager, "POST", "/admin/applications/" + byHand + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().is2xxSuccessful());
        assertThat(holdUntil(bookingOf(byHand))).isEqualTo(LocalDate.parse("2027-02-07"));

        long byBatch = application(student("SE180002", Gender.MALE), null, "PAID_WAITING_ALLOCATION");
        long round2 = application(student("SE180003", Gender.MALE), MOVE_IN, "PAID_WAITING_ALLOCATION");
        long batch = id(call(manager, "POST", "/admin/terms/" + spring + "/allocation-batches", "{}").andExpect(status().is2xxSuccessful()));
        call(manager, "POST", "/admin/allocation-batches/" + batch + "/commit", null).andExpect(status().isOk());
        assertThat(holdUntil(bookingOf(byBatch))).isEqualTo(LocalDate.parse("2027-02-07"));
        assertThat(holdUntil(bookingOf(round2))).isNull();

        tickAt("2027-01-25");
        assertThat(bookingStatus(bookingOf(byHand))).isEqualTo("ASSIGNED");
        assertThat(bookingStatus(bookingOf(byBatch))).isEqualTo("ASSIGNED");
        tickAt("2027-02-08");
        assertThat(bookingStatus(bookingOf(byHand))).isEqualTo("NO_SHOW");
    }

    // round 2 pays back exactly P before the move-in day; from then on both rounds count the days left alike
    @ParameterizedTest
    @CsvSource({"2027-01-23, true, 2456000", "2027-03-01, true, 1551000", "2027-01-23, false, 2508000", "2027-03-01, false, 1551000"})
    void leaving_paysBackTheDaysLeft(String date, boolean round2, long refund) throws Exception {
        setting(SettingKey.REFUND_PERCENT_VOLUNTARY, "100");
        long b = stay(student, "B1", round2 ? MOVE_IN : null, "CHECKED_IN");
        checkInRecord(b);
        day(date);
        checkOutAndSettle(b, "{\"items\":%s,\"photoIds\":[],\"leaveReason\":\"VOLUNTARY\"}".formatted(allOk()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roomRefundAmount").value(refund));
    }

    @ParameterizedTest
    @CsvSource({"100, true, 2456000", "50, true, 1228000", "100, false, 3000000", "50, false, 1500000"})
    void noShow_paysBackWhatTheRoundCost(String percent, boolean round2, long refund) {
        setting(SettingKey.REFUND_PERCENT_NO_SHOW, percent);
        stay(student, "B1", round2 ? MOVE_IN : null, "ASSIGNED");
        tickAt(round2 ? "2027-02-09" : "2027-01-19");
        assertThat(money(refunds(student).getFirst().get("amount"))).isEqualByComparingTo(String.valueOf(refund));
    }

    // R4 to R2 costs 1,200,000 more a term: 95 days left from the move-in day, 110 of round 1 on 10/01
    @ParameterizedTest
    @CsvSource({"true, 982000", "false, 1137000"})
    void transferBeforeMoveIn(boolean round2, long diff) throws Exception {
        long b = stay(student, "B1", round2 ? MOVE_IN : null, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET hold_until = '2027-02-20' WHERE id = ?").param(b).update();
        long dearer = bed(room(r2, "201", Gender.MALE), "B1");
        day("2027-01-10");
        var r = call(manager, "POST", "/admin/bookings/" + b + "/transfer", "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(dearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.diff").value(diff));
        assertThat(holdUntil(((Number) read(r, "$.booking.id")).longValue())).isEqualTo(LocalDate.parse("2027-02-20"));
    }

    @Test
    void reapplied_showsTheNewBed() throws Exception {
        booking(student, bed(room, "B1"), spring, "NO_SHOW");
        long again = stay(student, "B2", MOVE_IN, "ASSIGNED");
        call(token(student), "GET", "/me/room", null).andExpect(jsonPath("$.bedLabel").value("B2"));
        call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].bookingId").value(again));
    }
}
