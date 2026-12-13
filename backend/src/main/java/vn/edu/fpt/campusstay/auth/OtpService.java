package vn.edu.fpt.campusstay.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Student login with MSSV + a 6-digit code mailed to them. Uses real time (not the business Clock), like JWT,
 * so demo time travel never breaks login. The request answer never reveals whether the MSSV exists.
 */
@Service
public class OtpService {

    public static final String ACCEPTED = "Nếu MSSV hợp lệ, mã đăng nhập đã được gửi tới email trường của bạn.";

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    private record Code(long id, String codeHash, Instant expiresAt, Instant usedAt, int attempts) {}

    private final JdbcClient jdbc;
    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    private final JavaMailSender mail;
    private final Duration ttl;
    private final int maxAttempts;
    private final Duration resendInterval;
    private final int maxPerHour;
    private final String mailFrom;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;
    private Clock clock = Clock.systemUTC();

    public OtpService(JdbcClient jdbc, UserAccountRepository users, PasswordEncoder encoder, JwtService jwtService,
                      JavaMailSender mail,
                      @Value("${app.otp.ttl}") Duration ttl,
                      @Value("${app.otp.max-attempts}") int maxAttempts,
                      @Value("${app.otp.resend-interval}") Duration resendInterval,
                      @Value("${app.otp.max-per-hour}") int maxPerHour,
                      @Value("${app.otp.mail-from}") String mailFrom) {
        this.jdbc = jdbc;
        this.users = users;
        this.encoder = encoder;
        this.jwtService = jwtService;
        this.mail = mail;
        this.ttl = ttl;
        this.maxAttempts = maxAttempts;
        this.resendInterval = resendInterval;
        this.maxPerHour = maxPerHour;
        this.mailFrom = mailFrom;
        this.dummyHash = encoder.encode("dummy-otp-for-timing");
    }

    /** Tests only: move real time. */
    void setClock(Clock clock) {
        this.clock = clock;
    }

    /** Mails a new code when the MSSV belongs to an enabled account and the rate limits allow; otherwise does nothing. */
    @Transactional
    public void request(String studentCode) {
        // Row lock: two simultaneous requests for one student cannot both pass the rate limit.
        Optional<Long> userId = jdbc.sql("""
                        SELECT u.id FROM users u JOIN students s ON s.id = u.student_id
                        WHERE s.student_code = ? AND u.enabled FOR UPDATE OF u""")
                .param(normalize(studentCode)).query(Long.class).optional();
        if (userId.isEmpty()) {
            // Same BCrypt cost as a real code, so the answer time does not tell whether the MSSV exists (lỗi 16).
            encoder.encode("000000");
            return;
        }
        Instant now = clock.instant();
        int recent = count(userId.get(), now.minus(resendInterval));
        int lastHour = count(userId.get(), now.minus(Duration.ofHours(1)));
        if (recent > 0 || lastHour >= maxPerHour) {
            log.warn("OTP request rate-limited for user {} ({} in the last {}, {} in the last hour)",
                    userId.get(), recent, resendInterval, lastHour);
            encoder.encode("000000"); // same cost as mailing a code, so a refused request is not faster (lỗi 16)
            return;
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        jdbc.sql("INSERT INTO otp_codes (user_id, code_hash, expires_at, created_at) VALUES (?, ?, ?, ?)")
                .params(userId.get(), encoder.encode(code), Timestamp.from(now.plus(ttl)), Timestamp.from(now)).update();
        send(users.findById(userId.get()).orElseThrow().getEmail(), code);
    }

    /** Only the newest code counts; it works once, before it expires and before {@code maxAttempts} wrong tries. */
    @Transactional(noRollbackFor = BusinessException.class) // keep the wrong-attempt count when answering 401
    public AuthService.LoginResult verify(String studentCode, String code, boolean app) {
        UserAccount user = jdbc.sql("""
                        SELECT u.id FROM users u JOIN students s ON s.id = u.student_id
                        WHERE s.student_code = ? AND u.enabled""")
                .param(normalize(studentCode)).query(Long.class).optional()
                .flatMap(users::findById).orElseThrow(() -> invalidAfterHash(code));
        Code latest = jdbc.sql("""
                        SELECT id, code_hash, expires_at, used_at, attempts FROM otp_codes
                        WHERE user_id = ? ORDER BY id DESC LIMIT 1 FOR UPDATE""")
                .param(user.getId()).query(Code.class).optional().orElseThrow(() -> invalidAfterHash(code));
        Instant now = clock.instant();
        if (latest.usedAt() != null || !now.isBefore(latest.expiresAt()) || latest.attempts() >= maxAttempts) {
            throw invalidAfterHash(code);
        }
        String given = code == null ? "" : code.trim();
        // BCrypt first, always: a malformed code must cost the same as a wrong one.
        if (!encoder.matches(given, latest.codeHash()) || !given.matches("\\d{6}")) {
            jdbc.sql("UPDATE otp_codes SET attempts = attempts + 1 WHERE id = ?").param(latest.id()).update();
            throw invalid();
        }
        jdbc.sql("UPDATE otp_codes SET used_at = ? WHERE id = ?").params(Timestamp.from(now), latest.id()).update();
        JwtService.IssuedToken token = app ? jwtService.issueForApp(user) : jwtService.issue(user);
        return AuthService.LoginResult.of(token, user);
    }

    private int count(long userId, Instant since) {
        return jdbc.sql("SELECT count(*) FROM otp_codes WHERE user_id = ? AND created_at > ?")
                .params(userId, Timestamp.from(since)).query(Integer.class).single();
    }

    private void send(String to, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(to);
        message.setSubject("Mã đăng nhập CampusStay: " + code);
        message.setText("""
                Mã đăng nhập CampusStay của bạn là: %s

                Mã có hiệu lực trong %d phút và chỉ dùng được một lần.
                Nếu bạn không yêu cầu mã này, hãy bỏ qua email.""".formatted(code, ttl.toMinutes()));
        try {
            mail.send(message);
        } catch (MailException e) {
            log.error("Could not send the OTP mail to {}", to, e);
        }
    }

    private static String normalize(String studentCode) {
        return studentCode == null ? "" : studentCode.trim().toUpperCase(Locale.ROOT);
    }

    /** A refusal that costs one BCrypt check, like a wrong code, so timing does not tell whether the MSSV exists. */
    private BusinessException invalidAfterHash(String code) {
        encoder.matches(code == null ? "" : code, dummyHash);
        return invalid();
    }

    private static BusinessException invalid() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_OTP", "Mã đăng nhập không đúng hoặc đã hết hạn");
    }
}
