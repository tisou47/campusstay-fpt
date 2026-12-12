package vn.edu.fpt.campusstay;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.fpt.campusstay.auth.JwtService;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;
import vn.edu.fpt.campusstay.common.BackgroundMail;
import vn.edu.fpt.campusstay.common.PushClient;

import java.util.Set;
import java.util.UUID;

/** Base for integration tests: real PostgreSQL (Testcontainers) shared across the suite. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.payment.sepay.webhook-key=" + IntegrationTest.SEPAY_KEY, "app.jobs.scheduler-enabled=false",
                "app.upload-dir=target/test-uploads",
                "app.door-code.key=" + IntegrationTest.DOOR_CODE_KEY})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, IntegrationTest.MailAtOnce.class})
public abstract class IntegrationTest {

    /** The SePay webhook key every test context runs with. */
    protected static final String SEPAY_KEY = "test-webhook-key";

    /** A fixed 32-byte AES key (base64) for door codes. */
    protected static final String DOOR_CODE_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Autowired
    protected MockMvc mvc;

    // For the few tests that need real HTTP (Tomcat limits that MockMvc skips).
    @LocalServerPort
    protected int port;

    // Shared by every IT (one Spring context): OTP tests read the code from the captured mail.
    @MockitoBean
    protected JavaMailSender mailSender;

    // Off unless a test says enabled(): no phone, no key in the suite.
    @MockitoBean
    protected PushClient pushClient;

    @Autowired
    private UserAccountRepository userAccounts;

    @Autowired
    private JwtService jwtService;

    /** Mails go out before the request returns, so a test can check them and none leaks into the next test. */
    @TestConfiguration
    static class MailAtOnce {

        @Bean
        @Primary
        BackgroundMail mailAtOnce(JavaMailSender smtp) {
            return new BackgroundMail(smtp) {
                @Override
                public void send(SimpleMailMessage m) {
                    sendNow(m);
                }
            };
        }
    }

    /** A fresh user with the given roles, as an Authorization header value. */
    protected String bearer(Role... roles) {
        UserAccount user = userAccounts.save(new UserAccount(UUID.randomUUID() + "@fpt.edu.vn", null, Set.of(roles)));
        return "Bearer " + jwtService.issue(user).token();
    }
}
