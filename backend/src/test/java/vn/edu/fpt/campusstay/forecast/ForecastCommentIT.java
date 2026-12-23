package vn.edu.fpt.campusstay.forecast;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.allocation.FakeClaude;
import vn.edu.fpt.campusstay.common.Gender;

import javax.sql.DataSource;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Claude's comment on the forecast, with a local stand-in for Claude. */
class ForecastCommentIT extends ForecastTestBase {

    private static final FakeClaude CLAUDE = start();
    private static final String GOOD = "{\"tomTat\":\"Dự báo cho Spring2027 chỉ để tham khảo.\",\"dangChuY\":[\"Còn trống nhiều.\"],\"nenChuanBi\":[]}";

    private static FakeClaude start() {
        try {
            return new FakeClaude();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void useTheStandIn(DynamicPropertyRegistry r) {
        r.add("app.ai.url", CLAUDE::url);
        r.add("app.ai.key", () -> "test-key");
    }

    @AfterAll
    static void stop() {
        CLAUDE.close();
    }

    @Autowired DataSource dataSource;

    private long bed;

    /** One student lives in Fall 2026. */
    @BeforeEach
    void someoneLivesHere() {
        jdbc.sql("DELETE FROM ai_explanations").update();
        jdbc.sql("UPDATE academic_terms SET name = 'Spring2027' WHERE id = ?").param(spring).update();
        CLAUDE.reset();
        CLAUDE.replyText(GOOD, "end_turn");
        long room = room(r4, "7319", Gender.MALE);
        bed = bed(room, "B1");
        stay(student("SE187001", Gender.MALE), bed, fall, "CHECKED_IN", "2026-09-07");
    }

    private ResultActions comment(String token) throws Exception {
        return call(token, "POST", "/forecast/comment", null);
    }

    private long saved() {
        return jdbc.sql("SELECT count(*) FROM ai_explanations").query(Long.class).single();
    }

    @Test
    void onlyTotalsAreSent_andTheAnswerIsKept() throws Exception {
        comment(manager).andExpect(status().isOk()).andExpect(jsonPath("$.comment.tomTat").value("Dự báo cho Spring2027 chỉ để tham khảo."))
                .andExpect(jsonPath("$.comment.dangChuY[0]").value("Còn trống nhiều."))
                .andExpect(jsonPath("$.comment.nenChuanBi").isEmpty());

        assertThat(CLAUDE.lastBody().toString()).contains("Spring2027").doesNotContain("SE187001", "@fpt", "7319");
        comment(manager).andExpect(status().isOk()).andExpect(jsonPath("$.comment.tomTat").isNotEmpty());
        assertThat(CLAUDE.calls()).isEqualTo(1);
        assertThat(saved()).isEqualTo(1);
    }

    @Test
    void newFigures_askAgain() throws Exception {
        comment(manager).andExpect(status().isOk());
        stay(student("SE187002", Gender.MALE), bed(room(r4, "7320", Gender.MALE), "B1"), fall, "CHECKED_IN", "2026-09-07");

        comment(manager).andExpect(status().isOk());

        assertThat(CLAUDE.calls()).isEqualTo(2);
    }

    @Test
    void madeUpNumber_showsAndSavesNothing_thenAskingAgainWorks() throws Exception {
        CLAUDE.replyText("{\"tomTat\":\"Dự kiến 98765 người.\",\"dangChuY\":[],\"nenChuanBi\":[]}", "end_turn");
        comment(manager).andExpect(status().isOk()).andExpect(jsonPath("$.comment").value(nullValue()));
        assertThat(saved()).isZero();

        CLAUDE.status(500);
        comment(manager).andExpect(status().isOk()).andExpect(jsonPath("$.comment").value(nullValue()));

        CLAUDE.replyText(GOOD, "end_turn");
        comment(manager).andExpect(status().isOk()).andExpect(jsonPath("$.comment.tomTat").isNotEmpty());
    }

    @Test
    void nothingToForecast_is422_withoutCallingClaude() throws Exception {
        jdbc.sql("DELETE FROM bookings").update();
        jdbc.sql("UPDATE academic_terms SET status = 'DRAFT', start_date = '2028-09-01', end_date = '2028-12-20' WHERE id = ?").param(fall).update();

        comment(manager).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NO_FORECAST"));
        assertThat(CLAUDE.calls()).isZero();
    }

    @Test
    void whoMayAsk() throws Exception {
        comment(accountant).andExpect(status().isOk());
        comment(staff).andExpect(status().isForbidden());
        comment(token(student("SE187003", Gender.MALE))).andExpect(status().isForbidden());
    }

    /** Lát 19: a slow outside service must not use up the database connections. */
    @Test
    void noConnectionHeld_whileWaiting() throws Exception {
        AtomicInteger busy = new AtomicInteger(-1);
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        CLAUDE.onRequest(() -> busy.set(pool.getHikariPoolMXBean().getActiveConnections()));

        comment(manager).andExpect(status().isOk());

        assertThat(busy).hasValue(0);
    }
}
