package vn.edu.fpt.campusstay.auth;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.common.BusinessException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lỗi 16: an OTP request costs one BCrypt hash whether or not the MSSV exists, so timing does not reveal it.
 * Counting hashes instead of measuring time: timing is too noisy on CI.
 */
class OtpTimingIT extends IntegrationTest {

    private static final String CODE = "SE180777";

    @MockitoSpyBean PasswordEncoder encoder;
    @Autowired JdbcClient jdbc;
    @Autowired OtpService otp;

    long studentId;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.sql("DELETE FROM users WHERE student_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM students").update();
        String body = mvc.perform(post("/api/v1/admin/students").header("Authorization", bearer(Role.DORM_MANAGER))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"studentCode":"%s","fullName":"Trần Thị Bình","email":"binh@fpt.edu.vn","gender":"FEMALE","academicStatus":"ACTIVE"}"""
                                .formatted(CODE)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        studentId = ((Number) JsonPath.read(body, "$.id")).longValue();
        clearInvocations(encoder);
    }

    @Test
    void unknownStudentCode_hashesOnce() {
        otp.request("XX999999");
        verify(encoder, times(1)).encode(any());
    }

    @Test
    void lockedAccount_hashesOnce() {
        jdbc.sql("UPDATE users SET enabled = false WHERE student_id = ?").param(studentId).update();
        otp.request(CODE);
        verify(encoder, times(1)).encode(any());
    }

    @Test
    void knownStudent_hashesOnce() {
        otp.request(CODE);
        verify(encoder, times(1)).encode(any());
    }

    // A second request inside the resend interval is refused: it must not answer faster than an unknown MSSV.
    @Test
    void knownStudent_rateLimited_hashesOnce() {
        otp.request(CODE);
        clearInvocations(encoder);
        otp.request(CODE);
        verify(encoder, times(1)).encode(any());
    }

    // Entering a code: an unknown MSSV must cost the same BCrypt check as a wrong code for a real one.
    @Test
    void verify_unknownStudent_checksOnce() {
        assertThatThrownBy(() -> otp.verify("XX999999", "123456", false)).isInstanceOf(BusinessException.class);
        verify(encoder, times(1)).matches(any(), any());
    }

    @Test
    void verify_knownStudentWithoutCode_checksOnce() {
        assertThatThrownBy(() -> otp.verify(CODE, "123456", false)).isInstanceOf(BusinessException.class);
        verify(encoder, times(1)).matches(any(), any());
    }

    @Test
    void verify_wrongOrMalformedCode_checksOnceEach() {
        otp.request(CODE);
        clearInvocations(encoder);
        assertThatThrownBy(() -> otp.verify(CODE, "abc", false)).isInstanceOf(BusinessException.class);
        verify(encoder, times(1)).matches(any(), any());
        clearInvocations(encoder);
        assertThatThrownBy(() -> otp.verify("XX999999", "abc", false)).isInstanceOf(BusinessException.class);
        verify(encoder, times(1)).matches(any(), any());
    }
}
