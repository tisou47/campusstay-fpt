package vn.edu.fpt.campusstay.auth;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lát 22, T1 and spec 3.1: SUPER_ADMIN manages staff accounts; there is always one enabled admin left. */
class AccountAdminIT extends IntegrationTest {

    private static final Pattern TEMP = Pattern.compile("Mật khẩu tạm: (\\S+)");

    @Autowired JdbcClient jdbc;
    @Autowired UserAccountRepository users;
    @Autowired JwtService jwtService;

    UserAccount admin;
    String adminToken;

    @BeforeEach
    void setUp() {
        // Admins left by other tests would hide "last admin" mistakes.
        jdbc.sql("UPDATE users SET enabled = false WHERE student_id IS NULL AND 'SUPER_ADMIN' = ANY(roles)").update();
        admin = staff(Role.SUPER_ADMIN);
        adminToken = jwtService.issue(admin).token();
        reset(mailSender);
    }

    private UserAccount staff(Role... roles) {
        return users.save(new UserAccount(UUID.randomUUID() + "@fpt.edu.vn", null, Set.of(roles)));
    }

    private ResultActions as(String token, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req)
            throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions create(String email, String roles) throws Exception {
        return as(adminToken, post("/api/v1/admin/accounts")
                .content("{\"email\":\"" + email + "\",\"fullName\":\"Lê Văn Cường\",\"roles\":" + roles + "}"));
    }

    private ResultActions action(String token, long id, String what) throws Exception {
        return as(token, post("/api/v1/admin/accounts/" + id + "/" + what));
    }

    private ResultActions me(String token) throws Exception {
        return mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token));
    }

    private SimpleMailMessage lastMail(int expected) {
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(expected)).send(mail.capture());
        return mail.getValue();
    }

    private static String tempPassword(SimpleMailMessage m) {
        Matcher matcher = TEMP.matcher(m.getText());
        assertThat(matcher.find()).as("mail has the temporary password").isTrue();
        return matcher.group(1);
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private UserAccount reload(UserAccount u) {
        return users.findById(u.getId()).orElseThrow();
    }

    @Test
    void create_mailsTempPassword_andForcesChange() throws Exception {
        String email = UUID.randomUUID() + "@fpt.edu.vn";
        create(email, "[\"DORM_STAFF\"]").andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.fullName").value("Lê Văn Cường"))
                .andExpect(jsonPath("$.passwordChangeRequired").value(true))
                .andExpect(jsonPath("$.enabled").value(true));
        SimpleMailMessage m = lastMail(1);
        assertThat(m.getTo()).containsExactly(email);
        assertThat(m.getText()).contains("https://campusstay.bid", "72 giờ", "Spam").doesNotContainIgnoringCase("token");
        String temp = tempPassword(m);
        assertThat(temp).hasSize(12).doesNotContainAnyWhitespaces().matches("[^0O1lI]+");
        login(email, temp).andExpect(status().isOk()).andExpect(jsonPath("$.passwordChangeRequired").value(true));
    }

    @Test
    void create_rejectsDuplicateEmailIgnoringCase() throws Exception {
        String local = "a.b." + UUID.randomUUID();
        create(local.toUpperCase() + "@fpt.edu.vn", "[\"DORM_STAFF\"]").andExpect(status().isCreated());
        create(local + "@FPT.edu.vn", "[\"DORM_STAFF\"]").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    // R5: TC-115
    @Test
    void create_rejectsStudentRoleOrNone() throws Exception {
        create(UUID.randomUUID() + "@fpt.edu.vn", "[]").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ROLES"));
        create(UUID.randomUUID() + "@fpt.edu.vn", "[\"STUDENT\"]").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ROLES"));
        create(UUID.randomUUID() + "@fpt.edu.vn", "[\"DORM_STAFF\",\"STUDENT\"]")
                .andExpect(status().isUnprocessableContent());
    }

    // R5: TC-119
    @Test
    void onlySuperAdmin() throws Exception {
        for (Role role : List.of(Role.DORM_STAFF, Role.DORM_MANAGER, Role.ACCOUNTANT, Role.STUDENT)) {
            String t = jwtService.issue(staff(role)).token();
            as(t, get("/api/v1/admin/accounts")).andExpect(status().isForbidden());
            action(t, admin.getId(), "lock").andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/admin/accounts")).andExpect(status().isUnauthorized());
        assertThat(reload(admin).isEnabled()).isTrue();
    }

    /** Through the API, so the student gets their login account as in real use; returns that account's id. */
    private long studentAccount() throws Exception {
        jdbc.sql("DELETE FROM users WHERE student_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM students").update();
        mvc.perform(post("/api/v1/admin/students").header("Authorization", bearer(Role.DORM_MANAGER))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"studentCode":"SE189999","fullName":"Phạm Thu","email":"thu@fpt.edu.vn","gender":"FEMALE","academicStatus":"ACTIVE"}"""))
                .andExpect(status().isCreated());
        return jdbc.sql("SELECT id FROM users WHERE student_id IS NOT NULL").query(Long.class).single();
    }

    @Test
    void studentAccountId_isNotFound() throws Exception {
        long studentUser = studentAccount();
        for (String what : List.of("lock", "unlock", "reset-password")) {
            action(adminToken, studentUser, what).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        }
        as(adminToken, patch("/api/v1/admin/accounts/" + studentUser).content("{\"roles\":[\"SUPER_ADMIN\"]}"))
                .andExpect(status().isNotFound());
        assertThat(users.findById(studentUser).orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void lock_revokesTokens_unlock_doesNotReviveThem() throws Exception {
        UserAccount staff = staff(Role.DORM_STAFF);
        String old = jwtService.issue(staff).token();
        action(adminToken, staff.getId(), "lock").andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        me(old).andExpect(status().isUnauthorized());
        action(adminToken, staff.getId(), "unlock").andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        me(old).andExpect(status().isUnauthorized());
        me(jwtService.issue(reload(staff)).token()).andExpect(status().isOk());
    }

    @Test
    void roleChange_takesEffectImmediately() throws Exception {
        UserAccount acc = staff(Role.ACCOUNTANT, Role.DORM_STAFF);
        String old = jwtService.issue(acc).token();
        as(adminToken, patch("/api/v1/admin/accounts/" + acc.getId()).content("{\"roles\":[\"DORM_STAFF\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles").value(not(hasItem("ACCOUNTANT"))));
        me(old).andExpect(status().isUnauthorized());
        String fresh = jwtService.issue(reload(acc)).token();
        me(fresh).andExpect(status().isOk());
        // Approving a refund is for accountants (spec lát 10); a refund id that does not exist still answers 403 first.
        as(fresh, get("/api/v1/admin/accounts")).andExpect(status().isForbidden());
        assertThat(reload(acc).getRoles()).containsExactly(Role.DORM_STAFF);
    }

    @Test
    void patch_fullNameOnly_keepsTokens() throws Exception {
        UserAccount staff = staff(Role.DORM_STAFF);
        String old = jwtService.issue(staff).token();
        as(adminToken, patch("/api/v1/admin/accounts/" + staff.getId()).content("{\"fullName\":\"Ngô Minh\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Ngô Minh"));
        me(old).andExpect(status().isOk());
    }

    @Test
    void resetPassword_mailsNewTemp_andRevokes() throws Exception {
        UserAccount staff = staff(Role.DORM_MANAGER);
        String old = jwtService.issue(staff).token();
        action(adminToken, staff.getId(), "reset-password").andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true));
        me(old).andExpect(status().isUnauthorized());
        SimpleMailMessage m = lastMail(1);
        assertThat(m.getTo()).containsExactly(staff.getEmail());
        login(staff.getEmail(), tempPassword(m)).andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true));
    }

    // R5: TC-118
    @Test
    void cannotLockSelf_orLastAdmin_orDropLastAdminRole() throws Exception {
        action(adminToken, admin.getId(), "lock").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SELF_LOCK"));
        as(adminToken, patch("/api/v1/admin/accounts/" + admin.getId()).content("{\"roles\":[\"DORM_MANAGER\"]}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("LAST_ADMIN"));
        // A second admin, now locked: the first is still the last enabled one.
        UserAccount other = staff(Role.SUPER_ADMIN);
        String otherToken = jwtService.issue(other).token();
        action(otherToken, admin.getId(), "lock").andExpect(status().isOk());
        action(otherToken, admin.getId(), "unlock").andExpect(status().isOk());
        adminToken = jwtService.issue(reload(admin)).token(); // the lock ended the old one
        action(adminToken, other.getId(), "lock").andExpect(status().isOk());
        as(adminToken, patch("/api/v1/admin/accounts/" + admin.getId()).content("{\"roles\":[\"DORM_MANAGER\"]}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("LAST_ADMIN"));
        assertThat(reload(admin).isEnabled()).isTrue();
        assertThat(reload(admin).getRoles()).contains(Role.SUPER_ADMIN);
    }

    @Test
    void twoAdminsLockingEachOther_concurrently_leavesOne() throws Exception {
        for (int round = 0; round < 5; round++) {
            jdbc.sql("UPDATE users SET enabled = false WHERE student_id IS NULL AND 'SUPER_ADMIN' = ANY(roles)").update();
            UserAccount a = staff(Role.SUPER_ADMIN);
            UserAccount b = staff(Role.SUPER_ADMIN);
            String ta = jwtService.issue(a).token();
            String tb = jwtService.issue(b).token();
            HttpClient http = HttpClient.newHttpClient();
            CountDownLatch go = new CountDownLatch(1);
            CompletableFuture<Integer> aLocksB = CompletableFuture.supplyAsync(() -> lockOverHttp(http, go, ta, b.getId()));
            CompletableFuture<Integer> bLocksA = CompletableFuture.supplyAsync(() -> lockOverHttp(http, go, tb, a.getId()));
            go.countDown();
            List<Integer> statuses = List.of(aLocksB.get(), bLocksA.get());
            // The loser gets 422 LAST_ADMIN, or 401 when the winner already revoked its token before it was checked.
            assertThat(statuses).containsOnlyOnce(200);
            assertThat(statuses).filteredOn(s -> s != 200).allMatch(s -> s == 422 || s == 401);
            long enabledAdmins = jdbc.sql("""
                    SELECT count(*) FROM users WHERE student_id IS NULL AND enabled AND 'SUPER_ADMIN' = ANY(roles)""")
                    .query(Long.class).single();
            assertThat(enabledAdmins).isEqualTo(1);
        }
    }

    private int lockOverHttp(HttpClient http, CountDownLatch go, String token, long id) {
        try {
            go.await();
            HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/admin/accounts/" + id + "/lock"))
                    .header("Authorization", "Bearer " + token).POST(HttpRequest.BodyPublishers.noBody()).build();
            return http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void everyAction_isAudited_withoutSecrets() throws Exception {
        String email = UUID.randomUUID() + "@fpt.edu.vn";
        long id = ((Number) JsonPath.read(create(email, "[\"DORM_STAFF\"]").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        String firstTemp = tempPassword(lastMail(1));
        as(adminToken, patch("/api/v1/admin/accounts/" + id).content("{\"roles\":[\"DORM_MANAGER\"]}")).andExpect(status().isOk());
        action(adminToken, id, "lock").andExpect(status().isOk());
        action(adminToken, id, "unlock").andExpect(status().isOk());
        action(adminToken, id, "reset-password").andExpect(status().isOk());
        String secondTemp = tempPassword(lastMail(2));
        List<String> rows = jdbc.sql("""
                        SELECT action || ' ' || coalesce(actor_id::text, '') || ' '
                            || coalesce(before_state::text, '') || ' ' || coalesce(after_state::text, '')
                        FROM audit_log WHERE target_type = 'ACCOUNT' AND target_id = ? ORDER BY id""")
                .param(String.valueOf(id)).query(String.class).list();
        assertThat(rows).extracting(r -> r.substring(0, r.indexOf(' ')))
                .containsExactly("ACCOUNT_CREATE", "ACCOUNT_UPDATE", "ACCOUNT_LOCK", "ACCOUNT_UNLOCK", "ACCOUNT_RESET_PASSWORD");
        assertThat(rows).allMatch(r -> r.contains(" " + admin.getId() + " "));
        assertThat(String.join("\n", rows)).doesNotContain(firstTemp, secondTemp, "$2a$", "$2b$", "password_hash", "passwordHash");
    }

    @Test
    void list_excludesStudents() throws Exception {
        UserAccount staff = staff(Role.ACCOUNTANT);
        long student = studentAccount();
        UserAccount roleOnly = staff(Role.STUDENT); // a STUDENT role without a profile is not staff either
        String body = as(adminToken, get("/api/v1/admin/accounts")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> roles = JsonPath.read(body, "$[*].roles[*]");
        assertThat(roles).doesNotContain("STUDENT");
        List<Integer> ids = JsonPath.read(body, "$[*].id");
        assertThat(ids).contains(staff.getId().intValue(), admin.getId().intValue()).doesNotContain((int) student, roleOnly.getId().intValue());
        assertThat(body).doesNotContain("passwordHash", "$2a$");
    }
}
