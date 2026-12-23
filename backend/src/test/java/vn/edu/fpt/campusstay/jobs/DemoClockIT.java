package vn.edu.fpt.campusstay.jobs;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.MutableClock;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.BusinessClock;

import java.time.Clock;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec slice 5 §7 tests 9, 10 (demo half) and 11. Its own context (the property) so advancing the demo seed's terms
 * never reaches DemoSeedIT.
 */
@ActiveProfiles("demo")
@TestPropertySource(properties = "app.test.context=demo-clock")
class DemoClockIT extends IntegrationTest {

    @Autowired JdbcClient jdbc;
    @Autowired MutableClock clock;
    @Autowired DemoClockService demoClock;

    @org.junit.jupiter.api.BeforeEach
    @AfterEach
    void backToRealTime() {
        jdbc.sql("UPDATE demo_clock SET offset_seconds = 0 WHERE id = 1").update();
        clock.reset();
    }

    ResultActions advance(String token, String body) throws Exception {
        return mvc.perform(post("/api/v1/demo/clock/advance").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // R5: TC-140
    @Test
    void advance_validation() throws Exception {
        String manager = bearer(Role.DORM_MANAGER);
        for (String bad : new String[] {"{\"days\":-1}", "{\"hours\":-1,\"days\":2}", "{}", "{\"hours\":0,\"days\":0}",
                "{\"days\":401}", "{\"days\":400,\"hours\":1}"}) {
            advance(manager, bad).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("INVALID_ADVANCE"));
        }
        advance(bearer(Role.DORM_STAFF), "{\"hours\":1}").andExpect(status().isForbidden());
        advance(bearer(Role.STUDENT), "{\"hours\":1}").andExpect(status().isForbidden());
        assertThat(clock.offset()).isZero();

        advance(bearer(Role.SUPER_ADMIN), "{\"hours\":1}").andExpect(status().isOk())
                .andExpect(jsonPath("$.from").exists()).andExpect(jsonPath("$.to").exists())
                .andExpect(jsonPath("$.skipped").value(false));
        assertThat(clock.offset()).isEqualTo(Duration.ofHours(1));
        mvc.perform(get("/api/v1/clock").header("Authorization", manager))
                .andExpect(jsonPath("$.demo").value(true))
                .andExpect(jsonPath("$.offsetSeconds").value(3600))
                .andExpect(jsonPath("$.zone").value("Asia/Ho_Chi_Minh"));
    }

    @Test
    void offsetPersisted_newClockReadsIt() throws Exception {
        advance(bearer(Role.DORM_MANAGER), "{\"days\":5}").andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single()).isEqualTo(5 * 86_400L);

        BusinessClock restarted = new BusinessClock(Clock.systemUTC());
        demoClock.load(restarted);

        assertThat(restarted.offset()).isEqualTo(Duration.ofDays(5));
    }

    @Test
    void tokenAndOtpSurviveAdvance() throws Exception {
        String staff = bearer(Role.DORM_MANAGER);
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"studentCode\":\"SE200005\"}")).andExpect(status().isAccepted());
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, atLeastOnce()).send(mail.capture());
        Matcher code = Pattern.compile("(\\d{6})").matcher(mail.getValue().getSubject());
        assertThat(code.find()).isTrue();

        advance(staff, "{\"days\":30}").andExpect(status().isOk());

        mvc.perform(get("/api/v1/admin/terms").header("Authorization", staff)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentCode\":\"SE200005\",\"code\":\"" + code.group(1) + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").exists());
    }

    @Test
    void jobsRun_returnsReport() throws Exception {
        mvc.perform(post("/api/v1/demo/jobs/run").header("Authorization", bearer(Role.DORM_MANAGER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
        mvc.perform(post("/api/v1/demo/jobs/run").header("Authorization", bearer(Role.DORM_STAFF)))
                .andExpect(status().isForbidden());
    }

    @Autowired javax.sql.DataSource dataSource;

    /** Lát 26 dòng 28: while a tick runs, "Chạy tác vụ" answers at once instead of hanging. */
    // R5: TC-139
    @Test
    void runWhileTickRunning_returns409Immediately() throws Exception {
        try (java.sql.Connection other = dataSource.getConnection()) {
            other.createStatement().execute("SELECT pg_advisory_lock(" + JobRunner.JOB_LOCK_KEY + ")");
            try {
                long start = System.nanoTime();
                mvc.perform(post("/api/v1/demo/jobs/run").header("Authorization", bearer(Role.DORM_MANAGER)))
                        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("JOB_RUNNING"));
                assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
            } finally {
                other.createStatement().execute("SELECT pg_advisory_unlock(" + JobRunner.JOB_LOCK_KEY + ")");
            }
        }
        mvc.perform(post("/api/v1/demo/jobs/run").header("Authorization", bearer(Role.DORM_MANAGER))).andExpect(status().isOk());
    }
}
