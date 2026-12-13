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
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(user.getId()))
                .issuedAt(validFor.isNegative() ? expiresAt.minusSeconds(1) : now)
                .expiresAt(expiresAt)
                .claim("roles", user.getRoles().stream().map(Role::name).toList())
                .claim("ver", user.getTokenVersion())
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new IssuedToken(token, expiresAt);
    }
}
