package vn.edu.fpt.campusstay.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lát 22, lỗi 61 và 81: token carries {@code ver}; a token whose ver differs from the account's is dead. */
class TokenVersionIT extends IntegrationTest {

    @Autowired UserAccountRepository users;
    @Autowired JwtService jwtService;
    @Autowired JwtEncoder encoder;
    @Autowired JwtDecoder decoder;

    UserAccount user;

    @BeforeEach
    void setUp() {
        user = users.save(new UserAccount(UUID.randomUUID() + "@fpt.edu.vn", null, Set.of(Role.DORM_STAFF)));
    }

    private ResultActions me(String token) throws Exception {
        return mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token));
    }

    @Test
    void tokenWithoutVer_isRejected() throws Exception {
        // Shaped like a token issued before lát 22: valid signature, no ver claim.
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(String.valueOf(user.getId()))
                .issuedAt(now).expiresAt(now.plusSeconds(3600))
                .claim("roles", List.of("DORM_STAFF")).build();
        String legacy = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        me(legacy).andExpect(status().isUnauthorized());
    }

    // R5: TC-215
    @Test
    void bumpingVersion_rejectsOldToken() throws Exception {
        String old = jwtService.issue(user).token();
        me(old).andExpect(status().isOk());
        user.bumpTokenVersion();
        user = users.save(user);
        me(old).andExpect(status().isUnauthorized());
        me(jwtService.issue(user).token()).andExpect(status().isOk());
    }

    @Test
    void lockThenUnlock_doesNotRevivePhoneToken() throws Exception {
        String phone = jwtService.issueForApp(user).token();
        user.bumpTokenVersion();
        user.setEnabled(false);
        user = users.save(user);
        user.bumpTokenVersion();
        user.setEnabled(true);
        user = users.save(user);
        me(phone).andExpect(status().isUnauthorized());
    }

    @Test
    void freshToken_carriesCurrentVersion() throws Exception {
        user.bumpTokenVersion();
        user.bumpTokenVersion();
        user.bumpTokenVersion();
        user = users.save(user);
        assertThat(user.getTokenVersion()).isEqualTo(3);
        String token = jwtService.issue(user).token();
        assertThat(((Number) decoder.decode(token).getClaim("ver")).intValue()).isEqualTo(3);
        me(token).andExpect(status().isOk());
    }
}
