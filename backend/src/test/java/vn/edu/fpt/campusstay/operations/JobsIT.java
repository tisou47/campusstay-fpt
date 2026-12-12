package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobReport;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.registration.QuotaService;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Spec §5, §6 and tests 3, 4: same-bed rollover, no-show with its reminder. SPRING_2027 starts 2027-01-04. */
class JobsIT extends OperationsTestBase {

    @Autowired JobRunner jobs;
    @Autowired QuotaService quota;

    long student;
    long room;

    @BeforeEach
    void setUp() {
        student = student("SE180001", Gender.MALE);
        room = room(r4, "101", Gender.MALE);
    }

    JobReport tickAt(String isoDate) {
        clock.set(Instant.parse(isoDate + "T03:00:00Z"));
        return jobs.tick(clock.instant(), true);
    }

    long allocatedBooking(long studentId, long bedId) {
        long app = jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', 'ALLOCATED', now(), now()) RETURNING id""")
                .params(studentId, spring, r4).query(Long.class).single();
        long b = booking(studentId, bedId, spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(app, b).update();
        return b;
    }

    /** Review C1: one tick catching up past the no-show deadline still rolls a same-bed renewer over. */
    @Test
    void catchUpPastTheNoShowDeadline_sameBedRenewerRolledOver_notNoShow() {
        setting(SettingKey.NO_SHOW_DAYS, "7");
        long bedId = bed(room, "B1");
        long old = booking(student, bedId, fall, "CHECKED_IN");
        long renewed = booking(student, bedId, spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(old, renewed).update();
        tickAt("2027-01-03");
        tickAt("2027-01-13");
        assertThat(bookingStatus(old)).isEqualTo("CHECKED_OUT");
        assertThat(bookingStatus(renewed)).isEqualTo("CHECKED_IN");
    }

    @Test
    void sameBedRenewal_rolledOverOnTheNewStartDate() {
        long bedId = bed(room, "B1");
        long old = booking(student, bedId, fall, "CHECKED_IN");
        long renewed = booking(student, bedId, spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(old, renewed).update();
        // a renewal onto another bed is a normal check-out / check-in
        long other = student("SE180002", Gender.MALE);
        long otherOld = booking(other, bed(room, "B2"), fall, "CHECKED_IN");
        long otherNew = booking(other, bed(room, "B3"), spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(otherOld, otherNew).update();
        heldDeposit(student);

        tickAt("2027-01-03");
        assertThat(bookingStatus(renewed)).isEqualTo("ASSIGNED");
        JobReport report = tickAt("2027-01-04");

        Map<String, Object> o = jdbc.sql("SELECT status, check_out_date FROM bookings WHERE id = ?").param(old).query().singleRow();
        assertThat(o).containsEntry("status", "CHECKED_OUT");
        assertThat(o.get("check_out_date").toString()).isEqualTo("2026-12-31");
        Map<String, Object> n = jdbc.sql("SELECT status, check_in_date FROM bookings WHERE id = ?").param(renewed).query().singleRow();
        assertThat(n).containsEntry("status", "CHECKED_IN");
        assertThat(n.get("check_in_date").toString()).isEqualTo("2027-01-04");
        assertThat(bookingStatus(otherOld)).isEqualTo("OVERSTAY"); // slice 14 spec 5.1: another bed next term is no grace
        assertThat(bookingStatus(otherNew)).isEqualTo("ASSIGNED");
        assertThat(count("SELECT count(*) FROM inspection_records")).isZero();
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isZero();
        assertThat(count("SELECT count(*) FROM deposits WHERE status = 'HELD'")).isEqualTo(1);
        assertThat(report.items()).anySatisfy(i -> assertThat(i.job()).isEqualTo("TERM_ROLLOVER"));
    }

    @Test
    void noShow_reminderThreeDaysBefore_thenMarked_bedBack_depositRefunded() {
        long booking = allocatedBooking(student, bed(room, "B1"));
        heldDeposit(student);

        JobReport reminder = tickAt("2027-01-15"); // 2027-01-04 + 14 − 3
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(1)).send(mail.capture());
        assertThat(mail.getValue().getTo()).containsExactly("se180001@fpt.edu.vn");
        assertThat(mail.getValue().getText()).contains("18/01/2027");
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ?").param(student).query(String.class).single())
                .contains("18/01/2027");
        assertThat(reminder.items()).anySatisfy(i -> assertThat(i.summary()).contains("chưa nhận phòng"));

        tickAt("2027-01-18");
        assertThat(bookingStatus(booking)).isEqualTo("ASSIGNED");
        long before = quota.remaining(spring, r4, Gender.MALE);

        tickAt("2027-01-19");
        assertThat(bookingStatus(booking)).isEqualTo("NO_SHOW");
        assertThat(quota.remaining(spring, r4, Gender.MALE)).isEqualTo(before + 1);
        assertThat(jdbc.sql("SELECT status FROM room_applications WHERE student_id = ?").param(student).query(String.class).single())
                .isEqualTo("ALLOCATED");
        assertThat(refunds(student)).extracting(r -> r.get("kind")).containsExactly("DEPOSIT"); // REFUND_PERCENT_NO_SHOW 0
        assertThat(money(refunds(student).getFirst().get("amount"))).isEqualByComparingTo("500000");
        assertThat(jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(student).query(String.class).single())
                .isEqualTo("SETTLED");

        // the same day again changes nothing
        jdbc.sql("DELETE FROM job_runs").update();
        tickAt("2027-01-19");
        assertThat(refunds(student)).hasSize(1);
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void noShowRoomRefund_followsTheSetting_andKeepsTheDepositForAnotherBooking() {
        setting(SettingKey.REFUND_PERCENT_NO_SHOW, "100");
        long booking = allocatedBooking(student, bed(room, "B1"));
        heldDeposit(student);
        long later = term("SUMMER", 2027, "OPEN", "2027-05-10", "2027-08-20");
        booking(student, bed(room, "B2"), later, "ASSIGNED");

        tickAt("2027-01-19");
        assertThat(bookingStatus(booking)).isEqualTo("NO_SHOW");
        assertThat(refunds(student)).extracting(r -> r.get("kind")).containsExactly("ROOM_FEE");
        assertThat(money(refunds(student).getFirst().get("amount"))).isEqualByComparingTo("3000000");
        assertThat(jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(student).query(String.class).single())
                .isEqualTo("HELD");
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        assertThat(LocalDate.ofInstant(clock.instant(), vn.edu.fpt.campusstay.common.ClockConfig.ZONE)).isEqualTo("2027-01-19");
    }
}
