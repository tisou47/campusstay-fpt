package vn.edu.fpt.campusstay.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    private final AuditService audit;
    // Compared against when the email is unknown, so both failure paths cost the same time.
    private final String dummyHash;

    public AuthService(UserAccountRepository users, PasswordEncoder encoder, JwtService jwtService, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.jwtService = jwtService;
        this.audit = audit;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    @Transactional
    public LoginResult login(String email, String password) {
        Optional<UserAccount> found = users.findByEmail(UserAccount.normalizeEmail(email));
        String hash = found.map(UserAccount::getPasswordHash).orElse(dummyHash);
        boolean passwordOk = hash != null && encoder.matches(password, hash);
        if (found.isEmpty() || !passwordOk || !found.get().isEnabled()) {
            throw invalidCredentials();
        }
        UserAccount user = found.get();
        // Real time, like the token itself: demo time travel must not expire anyone's temporary password.
        Instant now = Instant.now();
        if (user.isPasswordChangeRequired() && user.getTempPasswordExpiresAt() != null
                && !now.isBefore(user.getTempPasswordExpiresAt())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "TEMP_PASSWORD_EXPIRED",
                    "Mật khẩu tạm đã hết hạn. Nhờ quản trị đặt lại.");
        }
        user.setLastLoginAt(now);
        return LoginResult.of(jwtService.issue(user), user);
    }

    @Transactional(readOnly = true)
    public UserView me(long userId) {
        return users.findById(userId).filter(UserAccount::isEnabled).map(UserView::of)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Phiên đăng nhập không hợp lệ"));
    }

    /** Needs the current password; every other session ends, and the caller gets a fresh token (spec 4.1). */
    @Transactional
    public LoginResult changePassword(long userId, String currentPassword, String newPassword) {
        UserAccount user = users.lockById(userId).orElseThrow(AuthService::invalidCredentials);
        String hash = user.getPasswordHash();
        if (hash == null || !encoder.matches(currentPassword, hash)) {
            throw invalidCredentials();
        }
        Passwords.checkNew(newPassword, user.getEmail(), hash, encoder);
        int before = user.getTokenVersion();
        user.changePassword(encoder.encode(newPassword));
        // Flushed before the audit row: AuditService writes last, and JPA would otherwise flush after it.
        users.saveAndFlush(user);
        audit.record("PASSWORD_CHANGE", AuditTarget.account(userId), version(before), version(user.getTokenVersion()), null);
        return LoginResult.of(jwtService.issue(user), user);
    }

    /** Ends every session of the caller, on every device (spec 4.1). */
    @Transactional
    public void logoutAll(long userId) {
        UserAccount user = users.lockById(userId).orElseThrow(BusinessException::notFound);
        int before = user.getTokenVersion();
        user.bumpTokenVersion();
        users.saveAndFlush(user);
        audit.record("LOGOUT_ALL", AuditTarget.account(userId), version(before), version(user.getTokenVersion()), null);
    }

    // Only the version goes into the audit log, never a password or its hash.
    static Map<String, Integer> version(int tokenVersion) {
        return Map.of("tokenVersion", tokenVersion);
    }

    private static BusinessException invalidCredentials() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
    }

    public record UserView(long id, String email, java.util.Set<Role> roles, boolean passwordChangeRequired) {
        static UserView of(UserAccount u) {
            return new UserView(u.getId(), u.getEmail(), u.getRoles(), u.isPasswordChangeRequired());
        }
    }

    /** {@code passwordChangeRequired}: the token only opens the change-password screen (spec 3.2). */
    public record LoginResult(String accessToken, java.time.Instant expiresAt, UserView user, boolean passwordChangeRequired) {
        static LoginResult of(JwtService.IssuedToken token, UserAccount user) {
            return new LoginResult(token.token(), token.expiresAt(), UserView.of(user), user.isPasswordChangeRequired());
        }
    }
}
