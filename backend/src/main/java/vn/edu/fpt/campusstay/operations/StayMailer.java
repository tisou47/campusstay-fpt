package vn.edu.fpt.campusstay.operations;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** No-show reminder email (spec slice 7 §6). A failure is only logged: the job's day must not roll back for it. */
@Component
class StayMailer {

    private static final Logger log = LoggerFactory.getLogger(StayMailer.class);

    private final JavaMailSender mail;
    private final String from;

    StayMailer(JavaMailSender mail, @Value("${app.otp.mail-from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    void noShowReminder(String to, String fullName, String termName, LocalDate deadline) {
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(to);
            m.setSubject("Nhắc nhận phòng ký túc xá — kỳ " + termName);
            m.setText("""
                    Chào %s,

                    Bạn đã được xếp phòng ký túc xá kỳ %s nhưng chưa nhận phòng.
                    Hạn chót nhận phòng là hết ngày %s. Sau hạn này giường sẽ được trả lại và bạn được coi là không đến.

                    Vui lòng tới quầy ký túc xá để làm thủ tục nhận phòng.""".formatted(fullName, termName,
                    deadline.format(NoShowJob.DATE)));
            mail.send(m);
        } catch (RuntimeException e) {
            log.error("Could not send the no-show reminder to {}", to, e);
        }
    }
}
