package vn.edu.fpt.campusstay.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import vn.edu.fpt.campusstay.IntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

/** With no MAIL_* variables set, the app keeps talking to the local Mailpit (dev machines, CI). */
class MailConfigIT extends IntegrationTest {

    @Autowired
    private MailProperties mail;

    @Test
    void defaultsStillPointAtMailpit() {
        assertThat(mail.getHost()).isEqualTo("localhost");
        assertThat(mail.getPort()).isEqualTo(1025);
        assertThat(mail.getUsername()).isNullOrEmpty();
        assertThat(mail.getPassword()).isNullOrEmpty();
        assertThat(mail.getProperties())
                .containsEntry("mail.smtp.auth", "false")
                .containsEntry("mail.smtp.starttls.enable", "false");
    }
}
