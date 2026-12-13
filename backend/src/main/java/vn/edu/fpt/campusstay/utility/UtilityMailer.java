package vn.edu.fpt.campusstay.utility;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.BackgroundMail;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** "Hóa đơn điện nước kỳ …" (lát 24 spec §5). A failure is only logged. */
@Component
class UtilityMailer {

    record Notice(String to, String fullName, String termName, String invoiceCode, BigDecimal amount, LocalDate due) {}

    private final BackgroundMail mail;
    private final String from;

    UtilityMailer(BackgroundMail mail, @Value("${app.otp.mail-from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    void send(Notice n) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(n.to());
        m.setSubject("Hóa đơn điện nước kỳ " + n.termName());
        m.setText("""
                Chào %s,

                Ký túc xá đã phát hành hóa đơn điện nước kỳ %s của bạn.
                Mã hóa đơn: %s
                Số tiền: %s đ
                Hạn thanh toán: %s

                Xem cách tính chi tiết và mã QR chuyển khoản tại mục "Hóa đơn" trên cổng sinh viên.
                Khi chuyển khoản, ghi đúng nội dung %s để hệ thống tự ghi nhận."""
                .formatted(n.fullName(), n.termName(), n.invoiceCode(),
                        NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(n.amount()),
                        n.due().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), n.invoiceCode()));
        mail.send(m);
    }
}
