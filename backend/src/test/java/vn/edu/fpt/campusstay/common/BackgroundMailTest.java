package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.concurrent.CountDownLatch;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class BackgroundMailTest {

    private final JavaMailSender smtp = mock(JavaMailSender.class);
    private final BackgroundMail background = new BackgroundMail(smtp);

    @AfterEach
    void stop() throws InterruptedException {
        background.stop();
    }

    @Test
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void send_returnsWhileSmtpIsStuck_thenSendsInOrder() {
        CountDownLatch smtpAnswers = new CountDownLatch(1);
        doAnswer(i -> {
            smtpAnswers.await();
            return null;
        }).when(smtp).send(any(SimpleMailMessage.class));
        SimpleMailMessage first = mail("first");
        SimpleMailMessage second = mail("second");

        background.send(first);
        background.send(second);
        smtpAnswers.countDown(); // only reached when send() did not wait

        verify(smtp, timeout(2000)).send(second);
        var order = inOrder(smtp);
        order.verify(smtp).send(first);
        order.verify(smtp).send(second);
    }

    @Test
    void aFailedMail_doesNotStopTheNext() {
        SimpleMailMessage bad = mail("bad");
        SimpleMailMessage good = mail("good");
        doThrow(new MailSendException("smtp down")).when(smtp).send(bad);

        background.send(bad);
        background.send(good);

        verify(smtp, timeout(2000)).send(good);
    }

    private static SimpleMailMessage mail(String subject) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setSubject(subject);
        return m;
    }
}
