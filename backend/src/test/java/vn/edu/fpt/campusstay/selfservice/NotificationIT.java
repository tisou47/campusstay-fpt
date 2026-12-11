package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import vn.edu.fpt.campusstay.common.Gender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 3.5: in-app notifications, each also sent by email. */
class NotificationIT extends SelfServiceTestBase {

    @Autowired NotificationService notifications;

    @Test
    void listedNewestFirst_markedRead_ownOnly() throws Exception {
        long a = student("SE130001", Gender.MALE);
        long b = student("SE130002", Gender.MALE);
        notifications.notify(a, "Thứ nhất", "Nội dung 1");
        clock.set(NOW.plusSeconds(60));
        notifications.notify(a, "Thứ hai", "Nội dung 2");
        notifications.notify(b, "Của B", "x");
        long other = jdbc.sql("SELECT id FROM notifications WHERE student_id = ?").param(b).query(Long.class).single();

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, org.mockito.Mockito.times(3)).send(sent.capture());
        assertThat(sent.getAllValues().getFirst().getTo()).containsExactly("se130001@fpt.edu.vn");
        assertThat(sent.getAllValues().getFirst().getSubject()).isEqualTo("Thứ nhất");

        String token = token(a);
        long newest = ((Number) read(call(token, "GET", "/me/notifications", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("Thứ hai"))
                .andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[1].title").value("Thứ nhất")), "$[0].id")).longValue();

        call(token, "POST", "/me/notifications/" + newest + "/read", null).andExpect(status().isNoContent());
        call(token, "GET", "/me/notifications", null).andExpect(jsonPath("$[0].read").value(true))
                .andExpect(jsonPath("$[1].read").value(false));
        call(token, "POST", "/me/notifications/" + other + "/read", null).andExpect(status().isNotFound());
    }

    @Test
    void mailFailure_stillNotified() throws Exception {
        long a = student("SE130001", Gender.MALE);
        doThrow(new MailSendException("down")).when(mailSender).send(any(SimpleMailMessage.class));
        notifications.notify(a, "Tiêu đề", "Nội dung");
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ?", a)).isEqualTo(1);
    }
}
