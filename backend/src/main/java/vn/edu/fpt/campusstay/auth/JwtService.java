package vn.edu.fpt.campusstay.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/** Issues access tokens. Uses real time (not the business Clock) so demo time travel never logs anyone out. */
@Service
public class JwtService {

    public record IssuedToken(String token, Instant expiresAt) {}

    /** Set on a token from a temporary password: it may only change the password (spec lát 22, 3.2). */
    static final String PASSWORD_CHANGE_CLAIM = "pcr";

    private final JwtEncoder encoder;
    private final Duration ttl;
    private final Duration appTtl;

    public JwtService(JwtEncoder encoder, @Value("${app.jwt.ttl}") Duration ttl,
                      @Value("${app.jwt.app-ttl}") Duration appTtl) {
        this.encoder = encoder;
        this.ttl = ttl;
        this.appTtl = appTtl;
    }

    public IssuedToken issue(UserAccount user) {
        return issue(user, ttl);
    }

    public IssuedToken issueForApp(UserAccount user) {
        return issue(user, appTtl);
    }

    IssuedToken issue(UserAccount user, Duration validFor) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(validFor);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .subject(String.valueOf(user.getId()))
                .issuedAt(validFor.isNegative() ? expiresAt.minusSeconds(1) : now)
                .expiresAt(expiresAt)
                .claim("roles", user.getRoles().stream().map(Role::name).toList())
                .claim("ver", user.getTokenVersion());
        if (user.isPasswordChangeRequired()) {
            claims.claim(PASSWORD_CHANGE_CLAIM, true);
        }
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
        return new IssuedToken(token, expiresAt);
    }
}
