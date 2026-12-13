package vn.edu.fpt.campusstay.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReviewFixesTest {

    @Test
    void blankJwtSecret_generatesRandomKeyPerStart() {
        SecurityConfig first = new SecurityConfig("");
        SecurityConfig second = new SecurityConfig("");
        UserAccount user = new UserAccount("a@fpt.edu.vn", "x", Set.of(Role.DORM_STAFF));
        String token = new JwtService(first.jwtEncoder(), Duration.ofHours(1), Duration.ofDays(30)).issue(user).token();

        assertThat(first.jwtDecoder().decode(token)).isNotNull();
        assertThatThrownBy(() -> second.jwtDecoder().decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void accountWithoutPassword_stillRunsPasswordCheck() {
        AtomicInteger matchesCalls = new AtomicInteger();
        PasswordEncoder counting = new PasswordEncoder() {
            public String encode(CharSequence raw) { return "hash:" + raw; }
            public boolean matches(CharSequence raw, String encoded) {
                matchesCalls.incrementAndGet();
                return encoded.equals("hash:" + raw);
            }
        };
        UserAccountRepository repo = mock(UserAccountRepository.class);
        when(repo.findByEmail("student@fpt.edu.vn"))
                .thenReturn(Optional.of(new UserAccount("student@fpt.edu.vn", null, Set.of(Role.STUDENT))));
        AuthService service = new AuthService(repo, counting, null, null);

        assertThatThrownBy(() -> service.login("student@fpt.edu.vn", "anything"))
                .isInstanceOf(BusinessException.class);
        assertThat(matchesCalls).hasValue(1);
    }
}
