package vn.edu.fpt.campusstay.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.fpt.campusstay.common.BackgroundMail;

import java.math.BigDecimal;

/** Lát 23 (BR-BT-06): monthly debt reminder. No account number: the student pays from the invoice in the app. */
@Component
class DebtMailer {

    private final BackgroundMail mail;
    private final String from;

    DebtMailer(BackgroundMail mail, @Value("${app.otp.mail-from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    void monthlyReminder(String to, String fullName, BigDecimal owed, int invoices) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject("Nhắc nợ ký túc xá");
        m.setText("""
                Chào %s,

                %s
                Bạn cũng có thể thanh toán tại https://campusstay.bid.""".formatted(fullName, DebtReminderJob.message(owed, invoices)));
        // After commit: a day that rolls back runs again next tick and must not mail twice.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    mail.send(m);
                }
            });
        } else {
            mail.send(m);
        }
    }
}
