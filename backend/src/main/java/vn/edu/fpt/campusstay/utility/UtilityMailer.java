package vn.edu.fpt.campusstay.utility;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** "Hóa đơn điện nước tháng MM/YYYY" (spec slice 8 §5). A failure is only logged. */
@Component
class UtilityMailer {

    private static final Logger log = LoggerFactory.getLogger(UtilityMailer.class);

    record Notice(String to, String fullName, String month, String invoiceCode, BigDecimal amount, LocalDate due) {}

    private final JavaMailSender mail;
    private final String from;

    UtilityMailer(JavaMailSender mail, @Value("${app.otp.mail-from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    void send(Notice n) {
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(n.to());
            m.setSubject("Hóa đơn điện nước tháng " + n.month());
            m.setText("""
                    Chào %s,

                    Ký túc xá đã phát hành hóa đơn điện nước tháng %s của bạn.
                    Mã hóa đơn: %s
                    Số tiền: %s đ
                    Hạn thanh toán: %s

                    Xem cách tính chi tiết và mã QR chuyển khoản tại mục "Hóa đơn" trên cổng sinh viên.
                    Khi chuyển khoản, ghi đúng nội dung %s để hệ thống tự ghi nhận."""
                    .formatted(n.fullName(), n.month(), n.invoiceCode(),
                            NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(n.amount()),
                            n.due().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), n.invoiceCode()));
            mail.send(m);
        } catch (RuntimeException e) {
            log.error("Could not send the utility invoice mail to {}", n.to(), e);
        }
    }
}
