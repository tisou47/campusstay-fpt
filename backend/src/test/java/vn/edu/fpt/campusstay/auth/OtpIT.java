package vn.edu.fpt.campusstay.auth;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OtpIT extends IntegrationTest {

    private static final Pattern SIX_DIGITS = Pattern.compile("(\\d{6})");
    private static final String CODE = "SE180123";

    @Autowired JdbcClient jdbc;
    @Autowired OtpService otp;

    String manager;
    long studentId;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.sql("DELETE FROM users WHERE student_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM students").update();
        reset(mailSender);
        manager = bearer(Role.DORM_MANAGER);
        String body = mvc.perform(post("/api/v1/admin/students").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content(student("ACTIVE")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        studentId = ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @AfterEach
    void realTime() {
        otp.setClock(Clock.systemUTC());
    }

    private static String student(String status) {
        return """
                {"studentCode":"%s","fullName":"Nguyễn Văn An","email":"an@fpt.edu.vn","gender":"MALE","academicStatus":"%s"}"""
                .formatted(CODE, status);
    }

    private ResultActions request(String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"studentCode\":\"" + code + "\"}"));
    }

    private ResultActions verifyCode(String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"studentCode\":\"" + CODE + "\",\"code\":\"" + code + "\"}"));
    }

    /** Every code mailed so far, oldest first. */
    private List<String> mailedCodes(int expectedMails) {
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(expectedMails)).send(mail.capture());
        return mail.getAllValues().stream().map(m -> {
            assertThat(m.getTo()).containsExactly("an@fpt.edu.vn");
            assertThat(m.getText()).contains("5 phút");
            Matcher matcher = SIX_DIGITS.matcher(m.getSubject());
            assertThat(m.getSubject()).startsWith("Mã đăng nhập CampusStay: ");
            assertThat(matcher.find()).isTrue();
            return matcher.group(1);
        }).toList();
    }

    private void advance(Duration by) {
        otp.setClock(Clock.offset(Clock.systemUTC(), by));
    }

    private static String wrong(String code) {
        return String.format("%06d", (Integer.parseInt(code) + 1) % 1_000_000);
    }

    @Test
    void requestThenVerify_issuesStudentToken_codeIsSingleUse() throws Exception {
        request(" se180123 ").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(OtpService.ACCEPTED));
        String code = mailedCodes(1).getFirst();

        String body = verifyCode(code).andExpect(status().isOk())
                .andExpect(jsonPath("$.user.roles").value(contains("STUDENT")))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.accessToken");
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        verifyCode(code).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
        assertThat(jdbc.sql("SELECT code_hash FROM otp_codes").query(String.class).single()).doesNotContain(code);
    }

    @Test
    void unknownStudent_sameResponse_noMail() throws Exception {
        String known = request(CODE).andReturn().getResponse().getContentAsString();
        reset(mailSender);
        String unknown = request("SE999999").andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        assertThat(unknown).isEqualTo(known);
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void fiveWrongAttempts_killTheCode() throws Exception {
        request(CODE);
        String code = mailedCodes(1).getFirst();
        for (int i = 0; i < 5; i++) {
            verifyCode(wrong(code)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
        }
        verifyCode(code).andExpect(status().isUnauthorized());
    }

    // R5: TC-005
    @Test
    void codeExpiresAfterFiveMinutes() throws Exception {
        request(CODE);
        String code = mailedCodes(1).getFirst();
        advance(Duration.ofMinutes(5).plusSeconds(1));
        verifyCode(code).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
    }

    // R5: TC-004
    @Test
    void codeStillValidJustBeforeFiveMinutes() throws Exception {
        request(CODE);
        String code = mailedCodes(1).getFirst();
        advance(Duration.ofMinutes(4).plusSeconds(50));
        verifyCode(code).andExpect(status().isOk());
    }

    // R5: TC-006
    @Test
    void rateLimited_twiceIn60s_oneMail_sixthInHour_noMail() throws Exception {
        request(CODE).andExpect(status().isAccepted());
        request(CODE).andExpect(status().isAccepted());
        mailedCodes(1);
        for (int i = 1; i <= 4; i++) {
            advance(Duration.ofSeconds(61L * i));
            request(CODE).andExpect(status().isAccepted());
        }
        reset(mailSender);
        advance(Duration.ofSeconds(61L * 5));
        request(CODE).andExpect(status().isAccepted()).andExpect(jsonPath("$.message").value(OtpService.ACCEPTED));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        assertThat(jdbc.sql("SELECT count(*) FROM otp_codes").query(Integer.class).single()).isEqualTo(5);
    }

    // R5: TC-214
    @Test
    void newCode_invalidatesTheOldOne() throws Exception {
        request(CODE);
        advance(Duration.ofSeconds(61));
        request(CODE);
        List<String> codes = mailedCodes(2);
        if (!codes.get(0).equals(codes.get(1))) { // one-in-a-million: both random codes equal
            verifyCode(codes.get(0)).andExpect(status().isUnauthorized());
        }
        verifyCode(codes.get(1)).andExpect(status().isOk());
    }

    // R5: TC-007
    @Test
    void droppedStudent_getsNoMail_untilActiveAgain() throws Exception {
        mvc.perform(put("/api/v1/admin/students/" + studentId).header("Authorization", manager)
                .contentType(MediaType.APPLICATION_JSON).content(student("DROPPED"))).andExpect(status().isOk());
        request(CODE).andExpect(status().isAccepted());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));

        mvc.perform(put("/api/v1/admin/students/" + studentId).header("Authorization", manager)
                .contentType(MediaType.APPLICATION_JSON).content(student("ACTIVE"))).andExpect(status().isOk());
        request(CODE).andExpect(status().isAccepted());
        verifyCode(mailedCodes(1).getFirst()).andExpect(status().isOk());
    }

    @Test
    void mailFailure_stillAccepted() throws Exception {
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("down"))
                .when(mailSender).send(any(SimpleMailMessage.class));
        request(CODE).andExpect(status().isAccepted());
        verify(mailSender, atLeast(1)).send(any(SimpleMailMessage.class));
    }

    /** Logs in with a fresh code; {@code extra} is appended to the JSON body, e.g. {@code ,"app":true}. */
    private String loginBody(String extra) throws Exception {
        reset(mailSender);
        request(CODE);
        return mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentCode\":\"" + CODE + "\",\"code\":\"" + mailedCodes(1).getFirst() + "\"" + extra + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static void assertExpiresIn(String body, Duration ttl) {
        assertThat(Instant.parse(JsonPath.<String>read(body, "$.expiresAt")))
                .isCloseTo(Instant.now().plus(ttl), within(1, ChronoUnit.MINUTES));
    }

    @Test
    void appLoginLastsThirtyDays() throws Exception {
        String body = loginBody(",\"app\":true");
        assertExpiresIn(body, Duration.ofDays(30));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + JsonPath.read(body, "$.accessToken")))
                .andExpect(status().isOk());
    }

    @Test
    void webLoginStillEightHours() throws Exception {
        assertExpiresIn(loginBody(""), Duration.ofHours(8));
        advance(Duration.ofSeconds(61));
        assertExpiresIn(loginBody(",\"app\":false"), Duration.ofHours(8));
    }

    @Test
    void lockedAccountRejectsAppToken() throws Exception {
        String token = "Bearer " + JsonPath.read(loginBody(",\"app\":true"), "$.accessToken");
        mvc.perform(get("/api/v1/me/profile").header("Authorization", token)).andExpect(status().isOk());
        jdbc.sql("UPDATE users SET enabled = false WHERE student_id = ?").param(studentId).update();
        mvc.perform(get("/api/v1/me/profile").header("Authorization", token)).andExpect(status().isUnauthorized());
    }
}
