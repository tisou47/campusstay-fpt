package vn.edu.fpt.campusstay.auth;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lát 22, spec 3.2 and 4.1: temporary password, self-service change, logout everywhere. */
class PasswordChangeIT extends IntegrationTest {

    static final String TEMP = "TamThoi2345";
    static final String NEW = "Matkhau@2026";

    @Autowired UserAccountRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwtService;
    @Autowired JdbcClient jdbc;

    UserAccount user;

    @BeforeEach
    void setUp() {
        user = new UserAccount(UUID.randomUUID() + "@fpt.edu.vn", null, Set.of(Role.DORM_STAFF));
        user.setTemporaryPassword(encoder.encode(TEMP), Instant.now().plus(72, ChronoUnit.HOURS));
        user = users.save(user);
    }

    private ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"" + password + "\"}"));
    }

    private String token(ResultActions r) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.accessToken");
    }

    private ResultActions change(String token, String current, String next) throws Exception {
        return mvc.perform(post("/api/v1/auth/change-password").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}"));
    }

    private ResultActions getAs(String token, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", "Bearer " + token));
    }

    private int version() {
        return jdbc.sql("SELECT token_version FROM users WHERE id = ?").param(user.getId()).query(Integer.class).single();
    }

    @Test
    void tempPasswordLogin_returnsRestrictedToken() throws Exception {
        String t = token(login(TEMP).andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true))
                .andExpect(jsonPath("$.user.passwordChangeRequired").value(true)));
        getAs(t, "/api/v1/auth/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true));
        for (String path : List.of("/api/v1/admin/students", "/api/v1/files/" + UUID.randomUUID(),
                "/api/v1/admin/audit-log", "/api/v1/me/profile")) {
            getAs(t, path).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        }
    }

    // R5: TC-117
    @Test
    void expiredTempPassword_isRefused() throws Exception {
        jdbc.sql("UPDATE users SET temp_password_expires_at = now() - interval '1 second' WHERE id = ?")
                .param(user.getId()).update();
        login(TEMP).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TEMP_PASSWORD_EXPIRED"));
    }

    @Test
    void changePassword_clearsFlag_andRevokesOldTokens() throws Exception {
        String old = token(login(TEMP));
        String fresh = token(change(old, TEMP, NEW).andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(false)));
        getAs(fresh, "/api/v1/admin/students").andExpect(status().isOk());
        getAs(old, "/api/v1/auth/me").andExpect(status().isUnauthorized());
        UserAccount saved = users.findById(user.getId()).orElseThrow();
        assertThat(saved.isPasswordChangeRequired()).isFalse();
        assertThat(saved.getTempPasswordExpiresAt()).isNull();
        login(NEW).andExpect(status().isOk()).andExpect(jsonPath("$.passwordChangeRequired").value(false));
    }

    // R5: TC-116
    @Test
    void changePassword_rejectsWeak() throws Exception {
        String t = token(login(TEMP));
        change(t, TEMP, "short").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
        change(t, TEMP, user.getEmail()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
        change(t, TEMP, user.getEmail().toUpperCase()).andExpect(status().isUnprocessableContent());
        change(t, TEMP, TEMP).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
    }

    @Test
    void changePassword_needsCurrentPassword() throws Exception {
        String t = token(login(TEMP));
        int before = version();
        change(t, "SaiMatKhau99", NEW).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        assertThat(version()).isEqualTo(before);
    }

    @Test
    void logoutAll_revokesEveryToken() throws Exception {
        UserAccount current = users.findById(user.getId()).orElseThrow();
        String web1 = jwtService.issue(current).token();
        String web2 = jwtService.issue(current).token();
        String app = jwtService.issueForApp(current).token();
        // Logging out everywhere also works while the password change is still pending.
        mvc.perform(post("/api/v1/auth/logout-all").header("Authorization", "Bearer " + web1))
                .andExpect(status().isNoContent());
        for (String t : List.of(web1, web2, app)) {
            getAs(t, "/api/v1/auth/me").andExpect(status().isUnauthorized());
        }
    }

    @Test
    void login_setsLastLoginAt() throws Exception {
        assertThat(users.findById(user.getId()).orElseThrow().getLastLoginAt()).isNull();
        login(TEMP).andExpect(status().isOk());
        assertThat(users.findById(user.getId()).orElseThrow().getLastLoginAt())
                .isCloseTo(Instant.now(), org.assertj.core.api.Assertions.within(1, ChronoUnit.MINUTES));
    }

    @Test
    void changePassword_isAudited_withoutSecrets() throws Exception {
        String t = token(login(TEMP));
        String fresh = token(change(t, TEMP, NEW).andExpect(status().isOk()));
        mvc.perform(post("/api/v1/auth/logout-all").header("Authorization", "Bearer " + fresh))
                .andExpect(status().isNoContent());
        List<String> rows = jdbc.sql("""
                        SELECT action || ' ' || coalesce(before_state::text, '') || ' ' || coalesce(after_state::text, '')
                        FROM audit_log WHERE target_type = 'ACCOUNT' AND target_id = ? ORDER BY id""")
                .param(String.valueOf(user.getId())).query(String.class).list();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).startsWith("PASSWORD_CHANGE ");
        assertThat(rows.get(1)).startsWith("LOGOUT_ALL ");
        assertThat(String.join("\n", rows)).doesNotContain(TEMP, NEW, "$2a$", "$2b$");
    }
}
