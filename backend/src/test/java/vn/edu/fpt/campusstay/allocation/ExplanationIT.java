package vn.edu.fpt.campusstay.allocation;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import vn.edu.fpt.campusstay.allocation.ExplanationClient.Explanation;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 32: explaining one room of a preview, with a local stand-in for Claude. */
class ExplanationIT extends AllocationTestBase {

    private static final FakeClaude CLAUDE = start();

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

    private long room;
    private long lives;
    private long second;
    private long third;

    /** Room 7319: one student lives there, two more apply. */
    @BeforeEach
    void threeInARoom() {
        jdbc.sql("DELETE FROM ai_explanations").update();
        CLAUDE.reset();
        room = room(r4, "7319", Gender.MALE);
        lives = student("SE187001", Gender.MALE, answers(1));
        second = student("SE187002", Gender.MALE, answers(2));
        third = student("SE187003", Gender.MALE, answers(4));
        jdbc.sql("UPDATE students SET cohort = 'KHOA_X1', major = 'NGANH_Y2'").update();
        booking(lives, bed(room, "B1"), "ASSIGNED");
        paidApp(second, r4);
        paidApp(third, r4);
    }

    private static String answers(int sleep) {
        return "{\"SLEEP_TIME\":" + sleep + ",\"WAKE_TIME\":2,\"CLEANLINESS\":5,\"NOISE\":1,\"GUESTS\":1,\"STUDY_IN_ROOM\":5}";
    }

    private ResultActions explain(String token, long batch, long roomId) throws Exception {
        return postAs(token, "/admin/allocation-batches/" + batch + "/rooms/" + roomId + "/explanation", null);
    }

    private ResultActions explain(long batch) throws Exception {
        return explain(manager, batch, room);
    }

    private static String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    // R5: TC-221
    @Test
    void nothingIdentifiable_isSent() throws Exception {
        explain(previewId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.explanation.tomTat").value(FakeClaude.GOOD.tomTat()));

        String sent = CLAUDE.lastBody().toString();
        assertThat(sent).contains("đang ở sẵn");
        for (String code : List.of("SE187001", "SE187002", "SE187003")) {
            assertThat(sent).doesNotContainIgnoringCase(code); // also inside the name and the email
        }
        assertThat(sent).doesNotContain("Sinh viên SE", "@fpt", "KHOA_X1", "NGANH_Y2", "7319", "DOM_A", "R4");
        JsonNode data = FakeClaude.JSON.readTree(CLAUDE.lastBody().at("/messages/0/content").asString());
        assertThat(names(data, new TreeSet<>())).containsExactlyInAnyOrder("trongSo", "loiSong", "cungKhoa", "cungNganh",
                "cauHoi", "ma", "muc1", "muc5", "nguoi", "nhan", "trangThai", "traLoi", "C1", "C2", "C3", "C4", "C5", "C6",
                "cap", "hai", "diemLoiSong", "tongDiem");
        assertThat(data.at("/nguoi")).hasSize(3);
        assertThat(data.at("/cap")).hasSize(3);
    }

    private static Set<String> names(JsonNode n, Set<String> into) {
        into.addAll(n.propertyNames());
        n.forEach(child -> names(child, into));
        return into;
    }

    // R5: TC-222
    @Test
    void samePreviewAgain_usesTheSavedOne() throws Exception {
        String first = body(explain(previewId()).andExpect(status().isOk()));
        String again = body(explain(previewId()).andExpect(status().isOk()));

        assertThat(CLAUDE.calls()).isEqualTo(1);
        assertThat(again).isEqualTo(first);
        List<Integer> ids = com.jayway.jsonpath.JsonPath.read(first, "$.studentIds");
        assertThat(ids).containsExactly((int) lives, (int) second, (int) third); // living there first, then by answers
        assertThat(count("SELECT count(*) FROM ai_explanations WHERE model = 'claude-haiku-5-5' AND input_tokens = 1500"
                + " AND output_tokens = 900")).isEqualTo(1);
    }

    @Test
    void changedAnswer_callsAgain() throws Exception {
        long batch = previewId();
        explain(batch).andExpect(status().isOk());
        jdbc.sql("UPDATE students SET lifestyle = CAST(? AS jsonb) WHERE id = ?").params(answers(5), third).update();

        explain(batch).andExpect(status().isOk()).andExpect(jsonPath("$.explanation.tomTat").isNotEmpty());

        assertThat(CLAUDE.calls()).isEqualTo(2);
    }

    static Stream<Arguments> failures() {
        return ExplanationClientTest.failures().filter(a -> !((String) a.get()[0]).startsWith("Bạn 3")); // this room has a third person
    }

    // R5: TC-223
    @ParameterizedTest(name = "{0}")
    @MethodSource("failures")
    void failures_saveNothing_andCommitStillWorks(String name, Consumer<FakeClaude> setUp) throws Exception {
        setUp.accept(CLAUDE);
        long batch = previewId();

        explain(batch).andExpect(status().isOk()).andExpect(jsonPath("$.explanation").value(nullValue()))
                .andExpect(jsonPath("$.studentIds.length()").value(3));
        assertThat(count("SELECT count(*) FROM ai_explanations")).isZero();
        commit(batch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMMITTED"));

        CLAUDE.reply(FakeClaude.GOOD);
        explain(batch).andExpect(status().isOk()).andExpect(jsonPath("$.explanation.diemHop[0]").value("Cùng ngủ sớm"));
        assertThat(CLAUDE.calls()).isEqualTo(2);
    }

    /** Lát 19: a slow outside service must not use up the database connections. */
    @Test
    void noConnectionHeld_whileWaiting() throws Exception {
        AtomicInteger busy = new AtomicInteger(-1);
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        CLAUDE.onRequest(() -> busy.set(pool.getHikariPoolMXBean().getActiveConnections()));

        explain(previewId()).andExpect(status().isOk());

        assertThat(busy).hasValue(0);
    }

    @Test
    void twoClicksAtOnce_keepTheFirst() throws Exception {
        long batch = previewId();
        CLAUDE.delay(Duration.ofMillis(500));
        CLAUDE.onRequest(() -> CLAUDE.reply(new Explanation("Lời số " + CLAUDE.calls(), List.of(), List.of())));
        CountDownLatch go = new CountDownLatch(1);
        Callable<String> click = () -> {
            go.await();
            return body(explain(batch).andExpect(status().isOk()));
        };
        List<String> answers = new ArrayList<>();
        try (ExecutorService both = Executors.newFixedThreadPool(2)) {
            List<Future<String>> clicks = List.of(both.submit(click), both.submit(click));
            go.countDown();
            for (Future<String> f : clicks) {
                answers.add(f.get());
            }
        }

        assertThat(CLAUDE.calls()).isEqualTo(2); // they did overlap
        assertThat(answers.get(0)).contains("Lời số").isEqualTo(answers.get(1));
        assertThat(count("SELECT count(*) FROM ai_explanations")).isEqualTo(1);
    }

    @Test
    void fewerThanTwoSurveys_neverCalls() throws Exception {
        jdbc.sql("UPDATE students SET lifestyle = NULL WHERE id = ?").param(second).update();
        jdbc.sql("UPDATE students SET lifestyle = '{\"RETIRED\":3}' WHERE id = ?").param(third).update();
        ResultActions preview = preview(manager, null)
                .andExpect(jsonPath("$.result.clusters[0].students['" + lives + "'].surveyed").value(true))
                .andExpect(jsonPath("$.result.clusters[0].students['" + second + "'].surveyed").value(false))
                .andExpect(jsonPath("$.result.clusters[0].students['" + third + "'].surveyed").value(false));

        explain(id(preview)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOT_ENOUGH_SURVEYS"));

        assertThat(CLAUDE.calls()).isZero();
    }

    // R5: TC-224
    @Test
    void onlyTheManager() throws Exception {
        long batch = previewId();
        for (Role role : List.of(Role.DORM_STAFF, Role.ACCOUNTANT, Role.STUDENT)) {
            explain(bearer(role), batch, room).andExpect(status().isForbidden());
        }
        mvc.perform(post(API + "/admin/allocation-batches/" + batch + "/rooms/" + room + "/explanation"))
                .andExpect(status().isUnauthorized());

        assertThat(CLAUDE.calls()).isZero();
    }

    @Test
    void unknownBatchOrRoom_404() throws Exception {
        long batch = previewId();
        explain(manager, batch + 99, room).andExpect(status().isNotFound());
        explain(manager, batch, room + 99).andExpect(status().isNotFound());

        assertThat(CLAUDE.calls()).isZero();
    }

    /** A preview made before the upgrade has no "surveyed" in its stored JSON. */
    @Test
    void previewSavedBeforeThisRelease_stillWorks() throws Exception {
        long batch = previewId();
        for (long s : List.of(lives, second, third)) {
            jdbc.sql("UPDATE allocation_batches SET result = result #- CAST(? AS text[]) WHERE id = ?")
                    .params("{clusters,0,students," + s + ",surveyed}", batch).update();
        }
        assertThat(count("SELECT count(*) FROM allocation_batches WHERE result::text LIKE '%surveyed%'")).isZero();

        getAs(manager, "/admin/allocation-batches/" + batch).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.clusters[0].students['" + lives + "'].surveyed").value(nullValue()));
        explain(batch).andExpect(status().isOk()).andExpect(jsonPath("$.explanation.tomTat").isNotEmpty());
    }
}
