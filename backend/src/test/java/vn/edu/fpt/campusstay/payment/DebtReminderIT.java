package vn.edu.fpt.campusstay.payment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Lát 23 (BR-BT-06): a student who left with an overdue bill gets a reminder, then one every 30 days. Today 2026-12-09. */
class DebtReminderIT extends OperationsTestBase {

    @Autowired JobRunner jobs;
    @Autowired InvoiceService invoices;
    @Autowired DebtReminderJob reminders;
    @Autowired TransactionTemplate tx;

    long student;
    long room;

    @BeforeEach
    void setUp() {
        student = student("SE180001", Gender.MALE);
        room = room(r4, "101", Gender.MALE);
    }

    long debt(long studentId, String bookingStatus, String dueAt) {
        long b = booking(studentId, bed(room, "B1"), fall, bookingStatus);
        return invoices.createCharge(studentId, fall, b, "DAMAGE", "Bồi thường hư hỏng tài sản khi trả phòng",
                new BigDecimal(300_000), Instant.parse(dueAt));
    }

    void tickAt(String isoDate) {
        jdbc.sql("DELETE FROM job_runs").update();
        clock.set(Instant.parse(isoDate + "T03:00:00Z"));
        jobs.tick(clock.instant(), true);
    }

    List<String> notes() {
        return jdbc.sql("SELECT body FROM notifications WHERE student_id = ? ORDER BY id").param(student).query(String.class).list();
    }

    LocalDate remindedOn() {
        return jdbc.sql("SELECT debt_reminded_on FROM students WHERE id = ?").param(student).query(LocalDate.class).optional()
                .orElse(null);
    }

    @Test
    void leftWithOverdueDebt_isReminded_pushAndMail() {
        debt(student, "CHECKED_OUT", "2026-12-01T03:00:00Z");
        tickAt("2026-12-09");
        assertThat(notes()).containsExactly(
                "Bạn còn nợ KTX 300.000 ₫ (1 hóa đơn). Vào ứng dụng CampusStay để thanh toán.");
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(1)).send(mail.capture());
        assertThat(mail.getValue().getTo()).containsExactly("se180001@fpt.edu.vn");
        assertThat(mail.getValue().getText()).contains("300.000 ₫").contains("1 hóa đơn").contains("https://campusstay.bid");
        assertThat(remindedOn()).isEqualTo(LocalDate.of(2026, 12, 9));
    }

    @Test
    void stillStaying_isNotReminded() {
        debt(student, "CHECKED_IN", "2026-12-01T03:00:00Z");
        tickAt("2026-12-09");
        assertThat(notes()).isEmpty();
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void notOverdueYet_isNotReminded() {
        debt(student, "CHECKED_OUT", "2026-12-20T03:00:00Z");
        tickAt("2026-12-09");
        assertThat(notes()).isEmpty();
    }

    @Test
    void nextReminder_after30Days_notBefore() {
        debt(student, "CHECKED_OUT", "2026-11-01T03:00:00Z");
        tickAt("2026-12-09");
        tickAt("2027-01-07"); // day 29
        assertThat(notes()).hasSize(1);
        tickAt("2027-01-08"); // day 30
        assertThat(notes()).hasSize(2);
        assertThat(remindedOn()).isEqualTo(LocalDate.of(2027, 1, 8));
    }

    @Test
    void catchUp60Days_remindsOnceOnToday() {
        debt(student, "CHECKED_OUT", "2026-12-01T03:00:00Z");
        jdbc.sql("""
                INSERT INTO job_runs (job_name, last_run_date, last_run_at, last_result)
                VALUES ('DEBT_REMINDER', '2026-12-08', now(), '[]'::jsonb)""").update();
        clock.set(Instant.parse("2027-02-07T03:00:00Z")); // 2026-12-09 + 60
        jobs.tick(clock.instant(), true);
        assertThat(notes()).hasSize(1); // review: past days of a catch-up send nothing, only today does
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
        assertThat(remindedOn()).isEqualTo(LocalDate.of(2027, 2, 7));
    }

    @Test
    void paidOff_stops() {
        long inv = debt(student, "CHECKED_OUT", "2026-11-01T03:00:00Z");
        tickAt("2026-12-09");
        jdbc.sql("UPDATE invoices SET paid_amount = amount, status = 'PAID', paid_at = now() WHERE id = ?").param(inv).update();
        tickAt("2027-01-08");
        assertThat(notes()).hasSize(1);
    }


    /** Review: a day that rolls back (it runs again next tick) must not have mailed anyone already. */
    @Test
    void rolledBackDay_sendsNoMail() {
        debt(student, "CHECKED_OUT", "2026-12-01T03:00:00Z");
        tx.executeWithoutResult(s -> {
            reminders.run(LocalDate.of(2026, 12, 9));
            s.setRollbackOnly();
        });
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        assertThat(remindedOn()).isNull();
    }
    @Test
    void mailHasNoFullAccountNumber() {
        setting(SettingKey.BANK_ACCOUNT_NO, "1234567890123");
        debt(student, "CHECKED_OUT", "2026-12-01T03:00:00Z");
        tickAt("2026-12-09");
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mail.capture());
        assertThat(mail.getValue().getText()).doesNotContain("1234567890123");
        assertThat(notes().getFirst()).doesNotContain("1234567890123");
    }
}
