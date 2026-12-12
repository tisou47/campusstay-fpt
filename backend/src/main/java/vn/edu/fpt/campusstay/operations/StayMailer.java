package vn.edu.fpt.campusstay.operations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.BackgroundMail;

import java.time.LocalDate;

/** No-show reminder email (spec slice 7 §6). A failure is only logged: the job's day must not roll back for it. */
@Component
class StayMailer {

    private final BackgroundMail mail;
    private final String from;

    StayMailer(BackgroundMail mail, @Value("${app.otp.mail-from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    void noShowReminder(String to, String fullName, String termName, LocalDate deadline) {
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
    }
}
