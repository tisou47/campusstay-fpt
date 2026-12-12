package vn.edu.fpt.campusstay.common;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Sends mails one by one on its own thread, so a request never waits for SMTP: confirming an allocation mails every
 * student, which outlasted nginx's 60 seconds. A failure is only logged.
 */
// shortcut: the queue lives in memory, so mails still waiting at a restart are lost; store them if they must arrive.
@Component
public class BackgroundMail {

    private static final Logger log = LoggerFactory.getLogger(BackgroundMail.class);

    private final JavaMailSender mail;
    private final ExecutorService queue = Executors.newSingleThreadExecutor(r -> new Thread(r, "mail"));

    public BackgroundMail(JavaMailSender mail) {
        this.mail = mail;
    }

    public void send(SimpleMailMessage m) {
        queue.execute(() -> sendNow(m));
    }

    protected void sendNow(SimpleMailMessage m) {
        try {
            mail.send(m);
        } catch (RuntimeException e) {
            log.error("Could not send the mail \"{}\" to {}", m.getSubject(), m.getTo(), e);
        }
    }

    @PreDestroy
    void stop() throws InterruptedException {
        queue.shutdown();
        if (!queue.awaitTermination(5, TimeUnit.SECONDS)) {
            log.warn("Stopped with {} mails not sent", queue.shutdownNow().size());
        }
    }
}
