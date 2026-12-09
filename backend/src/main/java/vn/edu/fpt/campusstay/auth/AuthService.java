package vn.edu.fpt.campusstay.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.util.Optional;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    // Compared against when the email is unknown, so both failure paths cost the same time.
    private final String dummyHash;

    public AuthService(UserAccountRepository users, PasswordEncoder encoder, JwtService jwtService) {
        this.users = users;
        this.encoder = encoder;
        this.jwtService = jwtService;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    @Transactional(readOnly = true)
    public LoginResult login(String email, String password) {
        Optional<UserAccount> found = users.findByEmail(UserAccount.normalizeEmail(email));
        String hash = found.map(UserAccount::getPasswordHash).orElse(dummyHash);
        boolean passwordOk = hash != null && encoder.matches(password, hash);
        if (found.isEmpty() || !passwordOk || !found.get().isEnabled()) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
        }
        UserAccount user = found.get();
        JwtService.IssuedToken token = jwtService.issue(user);
        return new LoginResult(token.token(), token.expiresAt(), UserView.of(user));
    }

    @Transactional(readOnly = true)
    public UserView me(long userId) {
        return users.findById(userId).filter(UserAccount::isEnabled).map(UserView::of)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Phiên đăng nhập không hợp lệ"));
    }

    public record UserView(long id, String email, java.util.Set<Role> roles) {
        static UserView of(UserAccount u) {
            return new UserView(u.getId(), u.getEmail(), u.getRoles());
        }
    }

    public record LoginResult(String accessToken, java.time.Instant expiresAt, UserView user) {}
}
