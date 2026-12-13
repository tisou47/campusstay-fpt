package vn.edu.fpt.campusstay.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.BackgroundMail;

import java.time.Duration;

/** The temporary password, to the staff member's own address only. No link carrying a token (spec lát 22, 3.2). */
@Component
class AccountMailer {

    private final BackgroundMail mail;
    private final String from;

    AccountMailer(BackgroundMail mail, @Value("${app.otp.mail-from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    void sendTemporaryPassword(String to, String fullName, String tempPassword, Duration validFor) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject("Tài khoản CampusStay của bạn");
        m.setText("""
                Chào %s,

                Quản trị hệ thống đã cấp mật khẩu tạm cho tài khoản CampusStay của bạn.

                Email đăng nhập: %s
                Mật khẩu tạm: %s

                Mật khẩu tạm dùng được trong %d giờ. Khi đăng nhập lần đầu, bạn sẽ được yêu cầu đặt mật khẩu mới.
                Trang đăng nhập: https://campusstay.bid

                Nếu thư này nằm trong thư mục Spam, hãy đánh dấu "Không phải thư rác".
                Nếu bạn không chờ thư này, hãy báo cho quản trị hệ thống.""".formatted(
                fullName == null || fullName.isBlank() ? "bạn" : fullName, to, tempPassword, validFor.toHours()));
        mail.send(m);
    }
}
