package vn.edu.fpt.campusstay.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.IntegrationTest;

import java.time.Duration;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(AuthIT.Endpoints.class)
@TestPropertySource(properties = {
        "app.bootstrap-admin.email=Boss@FPT.edu.vn",
        "app.bootstrap-admin.password=Boss@12345"})
class AuthIT extends IntegrationTest {

    @TestConfiguration
    @RestController
    static class Endpoints {
        @GetMapping("/api/v1/test-auth/admin-only")
        @PreAuthorize("hasRole('SUPER_ADMIN')")
        String adminOnly() {
            return "ok";
        }
    }

    @Autowired UserAccountRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwtService;
    @Autowired BootstrapAdmin bootstrapAdmin;

    UserAccount manager;

    @BeforeEach
    void setUp() {
        users.deleteAll();
        manager = users.save(new UserAccount("manager@fpt.edu.vn", encoder.encode("Secret@123"),
                Set.of(Role.DORM_MANAGER)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    @Test
    void login_withValidCredentials_returnsToken() throws Exception {
        login("manager@fpt.edu.vn", "Secret@123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value(not(emptyString())))
                .andExpect(jsonPath("$.expiresAt").exists())
                .andExpect(jsonPath("$.user.roles").value(hasItem("DORM_MANAGER")));
    }

    @Test
    void login_emailIsCaseAndSpaceInsensitive() throws Exception {
        login(" Manager@FPT.edu.vn ", "Secret@123").andExpect(status().isOk());
    }

    @Test
    void login_wrongPassword_and_unknownEmail_sameResponse() throws Exception {
        String wrongPassword = login("manager@fpt.edu.vn", "nope").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();
        String unknownEmail = login("ghost@fpt.edu.vn", "nope").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        assertThat(unknownEmail).isEqualTo(wrongPassword);
    }

    @Test
    void login_disabledUser_returns401() throws Exception {
        manager.disable();
        users.save(manager);
        login("manager@fpt.edu.vn", "Secret@123").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void me_withoutToken_returns401ApiError() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void me_withGarbageToken_returns401ApiError() throws Exception {
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void me_withExpiredToken_returns401ApiError() throws Exception {
        String expired = jwtService.issue(manager, Duration.ofMinutes(-5)).token();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void me_withValidToken_returnsUser() throws Exception {
        String token = jwtService.issue(manager, Duration.ofHours(1)).token();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("manager@fpt.edu.vn"))
                .andExpect(jsonPath("$.roles").value(hasItem("DORM_MANAGER")));
    }

    @Test
    void disabledUser_withOldToken_returns401() throws Exception {
        String token = jwtService.issue(manager, Duration.ofHours(1)).token();
        manager.disable();
        users.save(manager);

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/test-auth/admin-only").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void roleProtectedEndpoint_forbidsOtherRoles() throws Exception {
        UserAccount staff = users.save(new UserAccount("staff@fpt.edu.vn", encoder.encode("x"), Set.of(Role.DORM_STAFF)));
        String token = jwtService.issue(staff, Duration.ofHours(1)).token();
        mvc.perform(get("/api/v1/test-auth/admin-only").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void bootstrapAdmin_createdWhenNoUsers() throws Exception {
        users.deleteAll();
        bootstrapAdmin.run(null);
        assertThat(users.findAll()).singleElement().satisfies(u -> {
            assertThat(u.getEmail()).isEqualTo("boss@fpt.edu.vn");
            assertThat(u.getRoles()).contains(Role.SUPER_ADMIN, Role.DORM_MANAGER, Role.ACCOUNTANT, Role.DORM_STAFF);
        });
        login("boss@fpt.edu.vn", "Boss@12345").andExpect(status().isOk());
    }

    // A fresh demo database already holds the seeded student logins when the app first starts.
    @Test
    void bootstrapAdmin_createdWhenOnlyStudentAccountsExist(@Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc) throws Exception {
        users.deleteAll();
        long studentId = jdbc.sql("""
                        INSERT INTO students (student_code, email, full_name, gender, cohort, major)
                        VALUES ('SE189999', 'boot@fpt.edu.vn', 'A', 'MALE', 'K18', 'SE') RETURNING id""")
                .query(Long.class).single();
        users.save(UserAccount.student("boot@fpt.edu.vn", studentId));

        bootstrapAdmin.run(null);

        login("boss@fpt.edu.vn", "Boss@12345").andExpect(status().isOk());
        users.deleteAll();
        jdbc.sql("DELETE FROM students WHERE id = ?").param(studentId).update();
    }

    // The demo seed adds staff rows without a password (lát 22): nobody could log in to manage them.
    @Test
    void bootstrapAdmin_createdWhenOnlyPasswordlessStaffExist() throws Exception {
        users.deleteAll();
        users.save(new UserAccount("quay@campusstay.test", null, Set.of(Role.DORM_STAFF)));

        bootstrapAdmin.run(null);

        login("boss@fpt.edu.vn", "Boss@12345").andExpect(status().isOk());
    }

    @Test
    void bootstrapAdmin_skippedWhenUsersExist() throws Exception {
        bootstrapAdmin.run(null);
        assertThat(users.count()).isEqualTo(1);
    }
}
