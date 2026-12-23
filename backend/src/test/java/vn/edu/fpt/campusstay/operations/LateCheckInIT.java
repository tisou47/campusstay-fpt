package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.registration.ConcurrencyIT;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec đợt 2 §5. SPRING_2027 starts 04/01: the last day to check in is 18/01, a late day may be 19/01 to 01/02. */
class LateCheckInIT extends OperationsTestBase {

    static final String REASON = "Kẹt lịch thi ở quê";

    @Autowired JobRunner jobs;
    @Autowired StayService stays;

    long student;
    long room;
    long booking;

    @BeforeEach
    void setUp() {
        student = student("SE180001", Gender.MALE);
        room = room(r4, "101", Gender.MALE);
        booking = booking(student, bed(room, "B1"), spring, "ASSIGNED");
        day("2027-01-14");
    }

    void day(String date) {
        clock.set(Instant.parse(date + "T03:00:00Z"));
    }

    void tickAt(String date) {
        day(date);
        jobs.tick(clock.instant(), true);
    }

    String body(long bookingId, String reason, String date) {
        return "{\"bookingId\":%d,\"reason\":\"%s\",\"requestedOn\":\"%s\"}".formatted(bookingId, reason, date);
    }

    ResultActions ask(String date) throws Exception {
        return call(token(student), "POST", "/me/late-checkin", body(booking, REASON, date));
    }

    long requestId() {
        return jdbc.sql("SELECT id FROM late_checkin_requests WHERE student_id = ?").param(student).query(Long.class).single();
    }

    ResultActions approve(String until) throws Exception {
        return call(manager, "POST", "/admin/late-checkins/" + requestId() + "/approve", "{\"until\":\"" + until + "\"}");
    }

    ResultActions reject(String note) throws Exception {
        return call(manager, "POST", "/admin/late-checkins/" + requestId() + "/reject", "{\"note\":\"" + note + "\"}");
    }

    ResultActions list(String status) throws Exception {
        return call(staff, "GET", "/admin/late-checkins?status=" + status, null).andExpect(status().isOk());
    }

    LocalDate holdUntil(long bookingId) {
        return jdbc.sql("SELECT hold_until FROM bookings WHERE id = ?").param(bookingId)
                .query((rs, i) -> rs.getObject(1, LocalDate.class)).list().getFirst();
    }

    @ParameterizedTest
    @CsvSource({"2027-01-18, 422", "2027-01-19, 201", "2027-02-01, 201", "2027-02-02, 422"})
    void requestLimits(String date, int expected) throws Exception {
        call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].lateCheckIn.canRequest").value(true))
                .andExpect(jsonPath("$[0].lateCheckIn.earliest").value("2027-01-19"))
                .andExpect(jsonPath("$[0].lateCheckIn.latest").value("2027-02-01"))
                .andExpect(jsonPath("$[0].lateCheckIn.status").isEmpty());
        ResultActions r = ask(date).andExpect(status().is(expected));
        if (expected == 422) {
            r.andExpect(jsonPath("$.code").value("INVALID_DATE")).andExpect(jsonPath("$.details.earliest").value("2027-01-19"))
                    .andExpect(jsonPath("$.details.latest").value("2027-02-01"));
        } else {
            r.andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.requestedOn").value(date))
                    .andExpect(jsonPath("$.canRequest").value(false));
        }
    }

    @Test
    void requestLimits_neverPastTheTerm_andAReasonIsNeeded() throws Exception {
        jdbc.sql("UPDATE academic_terms SET end_date = '2027-01-25' WHERE id = ?").param(spring).update();
        ask("2027-01-25").andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.details.latest").value("2027-01-24"));
        call(token(student), "POST", "/me/late-checkin", body(booking, "a".repeat(9), "2027-01-20")).andExpect(status().isBadRequest());
        call(token(student), "POST", "/me/late-checkin", body(booking, " ".repeat(12), "2027-01-20")).andExpect(status().isBadRequest());
    }

    @Test
    void oncePerTerm() throws Exception {
        ask("2027-01-20").andExpect(status().isCreated());
        ask("2027-01-20").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LATE_REQUEST_EXISTS"));
        reject("Không có giấy tờ kèm theo").andExpect(status().isNoContent());
        call(staff, "POST", "/admin/late-checkins", body(booking, REASON, "2027-01-20")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LATE_REQUEST_EXISTS"));
        booking = ((Number) read(call(manager, "POST", "/admin/bookings/" + booking + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(bed(room, "B2"))).andExpect(status().isOk()), "$.booking.id")).longValue();
        ask("2027-01-20").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LATE_REQUEST_EXISTS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHECKED_IN", "NO_SHOW", "ROLLS_OVER", "PAST_DEADLINE"})
    void closedCases(String why) throws Exception {
        switch (why) {
            case "ROLLS_OVER" -> {
                long old = booking(student, bed(room, "B1"), fall, "CHECKED_IN");
                jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(old, booking).update();
                call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].lateCheckIn.canRequest").value(false));
            }
            case "PAST_DEADLINE" -> day("2027-01-19");
            default -> jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(why, booking).update();
        }
        ask("2027-01-20").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LATE_REQUEST_CLOSED"));
    }

    @Test
    void someoneElsesStay_isNotFound() throws Exception {
        call(token(student("SE180002", Gender.MALE)), "POST", "/me/late-checkin", body(booking, REASON, "2027-01-20"))
                .andExpect(status().isNotFound());
    }

    @Test
    void pendingHoldsTheBed() throws Exception {
        ask("2027-01-25").andExpect(status().isCreated());
        list("PENDING").andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].bookingId").value(booking))
                .andExpect(jsonPath("$[0].studentCode").value("SE180001")).andExpect(jsonPath("$[0].room").value("DOM_A-101"))
                .andExpect(jsonPath("$[0].bedLabel").value("B1")).andExpect(jsonPath("$[0].reason").value(REASON))
                .andExpect(jsonPath("$[0].deadline").value("2027-01-18")).andExpect(jsonPath("$[0].latest").value("2027-02-01"))
                .andExpect(jsonPath("$[0].createdByStudent").value(true));
        tickAt("2027-01-19");
        assertThat(bookingStatus(booking)).isEqualTo("ASSIGNED");
        call(staff, "GET", "/admin/upcoming-no-shows", null).andExpect(jsonPath("$[0].lateCheckIn.status").value("PENDING"))
                .andExpect(jsonPath("$[0].booking.id").value(booking)).andExpect(jsonPath("$[0].deadline").value("2027-01-18"));
        tickAt("2027-01-25");
        assertThat(bookingStatus(booking)).isEqualTo("ASSIGNED");
        tickAt("2027-01-26");
        assertThat(bookingStatus(booking)).isEqualTo("NO_SHOW");
        list("PENDING").andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void approvedHoldsUntilTheDay() throws Exception {
        ask("2027-01-20").andExpect(status().isCreated());
        approve("2027-01-22").andExpect(status().isNoContent());
        assertThat(holdUntil(booking)).isEqualTo(LocalDate.parse("2027-01-22"));
        call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].checkInDeadline").value("2027-01-22"))
                .andExpect(jsonPath("$[0].lateCheckIn.status").value("APPROVED")).andExpect(jsonPath("$[0].lateCheckIn.approvedOn").value("2027-01-22"));
        list("DECIDED").andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].approvedOn").value("2027-01-22"));
        tickAt("2027-01-18");
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        tickAt("2027-01-19");
        tickAt("2027-01-22");
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
        assertThat(bookingStatus(booking)).isEqualTo("ASSIGNED");
        long other = booking(student("SE180002", Gender.MALE), bed(room, "B2"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET hold_until = '2027-01-22' WHERE id = ?").param(other).update();
        checkIn(staff, other, allOk(), null).andExpect(status().isOk());
        tickAt("2027-01-23");
        assertThat(bookingStatus(booking)).isEqualTo("NO_SHOW");
        assertThat(bookingStatus(other)).isEqualTo("CHECKED_IN");
    }

    @Test
    void catchUpAfterMissedDays() throws Exception {
        ask("2027-01-25").andExpect(status().isCreated());
        tickAt("2027-01-15");
        tickAt("2027-01-30");
        assertThat(bookingStatus(booking)).isEqualTo("NO_SHOW");
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void rejectedAfterTheDeadline() throws Exception {
        ask("2027-01-25").andExpect(status().isCreated());
        tickAt("2027-01-20");
        reject("Không có giấy tờ kèm theo").andExpect(status().isNoContent());
        assertThat(bookingStatus(booking)).isEqualTo("ASSIGNED");
        tickAt("2027-01-21");
        assertThat(bookingStatus(booking)).isEqualTo("NO_SHOW");
    }

    @Test
    void approveLimits() throws Exception {
        ask("2027-01-25").andExpect(status().isCreated());
        day("2027-01-20");
        for (String until : List.of("2027-01-18", "2027-01-19", "2027-02-02")) {
            approve(until).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_DATE"));
        }
        reject("ngắn").andExpect(status().isBadRequest());
        approve("2027-01-20").andExpect(status().isNoContent());
        approve("2027-01-21").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_DECIDED"));
        reject("Không có giấy tờ kèm theo").andExpect(status().isConflict());
    }

    @Test
    void approvingAfterTheBedWasLost_isClosed() throws Exception {
        ask("2027-01-25").andExpect(status().isCreated());
        tickAt("2027-01-26");
        approve("2027-01-27").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LATE_REQUEST_CLOSED"));
    }

    /** The job read the booking as due, the approval lands first: never approved and lost. */
    @Test
    void approveRacesNoShow() throws Exception {
        ask("2027-01-20").andExpect(status().isCreated());
        day("2027-01-21");
        for (int i = 0; i < 8; i++) {
            jdbc.sql("DELETE FROM checkout_settlements").update();
            jdbc.sql("UPDATE bookings SET status = 'ASSIGNED', hold_until = NULL WHERE id = ?").param(booking).update();
            jdbc.sql("UPDATE late_checkin_requests SET status = 'PENDING', approved_on = NULL").update();
            List<MvcResult> r = ConcurrencyIT.race(List.of(() -> approve("2027-01-25").andReturn(), () -> {
                stays.noShow(booking, LocalDate.parse("2027-01-21"));
                return null;
            }));
            boolean approved = r.getFirst().getResponse().getStatus() == 204;
            assertThat(bookingStatus(booking)).isEqualTo(approved ? "ASSIGNED" : "NO_SHOW");
        }
        jdbc.sql("UPDATE bookings SET status = 'ASSIGNED', hold_until = '2027-01-25' WHERE id = ?").param(booking).update();
        stays.noShow(booking, LocalDate.parse("2027-01-21"));
        assertThat(bookingStatus(booking)).isEqualTo("ASSIGNED");
    }

    @Test
    void transferKeepsThePendingRequest() throws Exception {
        ask("2027-01-25").andExpect(status().isCreated());
        long moved = ((Number) read(call(manager, "POST", "/admin/bookings/" + booking + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(bed(room, "B2"))).andExpect(status().isOk()), "$.booking.id")).longValue();
        list("PENDING").andExpect(jsonPath("$[0].bookingId").value(moved));
        approve("2027-01-25").andExpect(status().isNoContent());
        assertThat(holdUntil(moved)).isEqualTo(LocalDate.parse("2027-01-25"));
    }

    /** Lost the bed while asking, then applied again in round 2: the old request says nothing about the new stay. */
    @Test
    void aNewStayOfTheTerm_doesNotInheritTheOldRequest() throws Exception {
        ask("2027-01-25").andExpect(status().isCreated());
        jdbc.sql("UPDATE bookings SET status = 'NO_SHOW' WHERE id = ?").param(booking).update();
        long app = jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', 'ALLOCATED', now(), ?) RETURNING id""")
                .params(student, spring, r4, ts(Instant.parse("2027-01-15T03:00:00Z"))).query(Long.class).single();
        long again = booking(student, bed(room, "B2"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(app, again).update();
        list("PENDING").andExpect(jsonPath("$", hasSize(0)));
        call(token(student), "GET", "/me/stays", null).andExpect(jsonPath("$[0].lateCheckIn.status").isEmpty())
                .andExpect(jsonPath("$[0].lateCheckIn.canRequest").value(false));
        approve("2027-01-25").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LATE_REQUEST_CLOSED"));
        tickAt("2027-01-19");
        assertThat(bookingStatus(again)).isEqualTo("NO_SHOW");
    }

    @Test
    void roles() throws Exception {
        call(token(student), "GET", "/admin/late-checkins?status=PENDING", null).andExpect(status().isForbidden());
        call(token(student), "POST", "/admin/late-checkins", body(booking, REASON, "2027-01-20")).andExpect(status().isForbidden());
        call(staff, "POST", "/admin/late-checkins", body(booking, REASON, "2027-01-20")).andExpect(status().isCreated());
        list("PENDING").andExpect(jsonPath("$[0].createdByStudent").value(false));
        for (String action : List.of("/approve", "/reject")) {
            call(staff, "POST", "/admin/late-checkins/" + requestId() + action, action.equals("/approve") ? "{\"until\":\"2027-01-20\"}"
                    : "{\"note\":\"Không có giấy tờ kèm theo\"}").andExpect(status().isForbidden());
        }
    }

    @Test
    void studentIsNotified_andEverythingIsAudited() throws Exception {
        ask("2027-01-20").andExpect(status().isCreated());
        approve("2027-01-20").andExpect(status().isNoContent());
        String told = "SELECT body FROM notifications WHERE student_id = ?";
        assertThat(jdbc.sql(told).param(student).query(String.class).single()).contains("20/01/2027");
        jdbc.sql("DELETE FROM notifications").update();
        jdbc.sql("UPDATE late_checkin_requests SET status = 'PENDING', approved_on = NULL").update();
        reject("Không có giấy tờ kèm theo").andExpect(status().isNoContent());
        assertThat(jdbc.sql(told).param(student).query(String.class).single()).contains("Không có giấy tờ kèm theo");
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE action LIKE 'LATE%' ORDER BY id").query(String.class).list())
                .containsExactly("LATE_CHECKIN_REQUEST", "LATE_CHECKIN_DECIDE", "LATE_CHECKIN_DECIDE");
    }

    @Test
    void todoForManagerOnly() throws Exception {
        String count = "$[?(@.key == 'LATE_CHECKIN')].count";
        ask("2027-01-20").andExpect(status().isCreated());
        call(manager, "GET", "/dashboard/todo", null).andExpect(jsonPath(count).value(1))
                .andExpect(jsonPath("$[?(@.key == 'LATE_CHECKIN')].link").value("/front-desk?tab=late"));
        call(staff, "GET", "/dashboard/todo", null).andExpect(jsonPath("$[?(@.key == 'LATE_CHECKIN')]", hasSize(0)));
    }
}
