package vn.edu.fpt.campusstay.allocation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import vn.edu.fpt.campusstay.allocation.ExplanationClient.Explanation;

import java.text.Normalizer;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Slice 32: the real SDK call to Claude, against a local stand-in. Whatever goes wrong, the caller gets nothing, not an error. */
@ExtendWith(OutputCaptureExtension.class)
class ExplanationClientTest {

    private static final String MODEL = "claude-haiku-5-5";

    private FakeClaude claude;

    @BeforeEach
    void start() throws Exception {
        claude = new FakeClaude();
    }

    @AfterEach
    void stop() {
        claude.close();
    }

    private ExplanationClient client(String key) {
        return new ExplanationClient(key, MODEL, claude.url());
    }

    @Test
    void sendsModelEffortSchema_andReadsTheAnswer() {
        ExplanationClient.Reply reply = client("test-key").ask("Chỉ dẫn", "Dữ liệu", 2).orElseThrow();

        assertThat(reply).isEqualTo(new ExplanationClient.Reply(FakeClaude.GOOD, 1500, 900));
        var body = claude.lastBody();
        assertThat(body.at("/model").asString()).isEqualTo(MODEL);
        assertThat(body.at("/max_tokens").asInt()).isEqualTo(4000);
        assertThat(body.at("/system").asString()).isEqualTo("Chỉ dẫn");
        assertThat(body.at("/messages")).hasSize(1);
        assertThat(body.at("/messages/0/content").asString()).isEqualTo("Dữ liệu");
        assertThat(body.at("/output_config/effort").asString()).isEqualTo("low");
        assertThat(body.at("/output_config/format/type").asString()).isEqualTo("json_schema");
        assertThat(body.at("/output_config/format/schema/properties").propertyNames())
                .containsExactlyInAnyOrder("tomTat", "diemHop", "canLuuY");
        assertThat(body.propertyNames()).doesNotContain("temperature", "top_p", "top_k", "fallbacks");
        assertThat(claude.lastKey()).isEqualTo("test-key");
    }

    static Stream<Arguments> failures() {
        return Stream.of(
                failure("500", c -> c.status(500)),
                failure("429", c -> c.status(429)),
                failure("401", c -> c.status(401)),
                failure("refusal", c -> c.replyText("", "refusal")),
                failure("max_tokens", c -> c.replyText(FakeClaude.JSON.writeValueAsString(FakeClaude.GOOD), "max_tokens")),
                failure("JSON hỏng", c -> c.replyText("{\"tomTat\":", "end_turn")),
                failure("thiếu trường", c -> c.replyText("{\"tomTat\":\"Hợp nhau.\"}", "end_turn")),
                failure("tóm tắt trống", c -> c.reply(new Explanation(" \n ", List.of("a"), List.of()))),
                failure("tóm tắt 401 ký tự", c -> c.reply(new Explanation("a".repeat(401), List.of(), List.of()))),
                failure("4 ý", c -> c.reply(new Explanation("Hợp.", List.of("a", "b", "c", "d"), List.of()))),
                failure("ý 161 ký tự", c -> c.reply(new Explanation("Hợp.", List.of(), List.of("a".repeat(161))))),
                failure("ý trống", c -> c.reply(new Explanation("Hợp.", List.of(""), List.of()))),
                failure("Bạn 3 không có", c -> c.reply(new Explanation("Hợp.", List.of("Bạn 3 ngủ sớm"), List.of()))),
                failure("bạn 0", c -> c.reply(new Explanation("Hợp với bạn 0.", List.of(), List.of()))),
                failure("số quá lớn", c -> c.reply(new Explanation("Bạn 99999999999 hợp.", List.of(), List.of()))),
                failure("Bạn 3 tách dấu", c -> c.reply(new Explanation(
                        Normalizer.normalize("Bạn 3 hợp.", Normalizer.Form.NFD), List.of(), List.of()))));
    }

    private static Arguments failure(String name, Consumer<FakeClaude> setUp) {
        return Arguments.of(name, setUp);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("failures")
    void failures_giveNothing_andCallOnce(String name, Consumer<FakeClaude> setUp) {
        setUp.accept(claude);

        assertThat(client("test-key").ask("s", "d", 2)).isEmpty();
        assertThat(claude.calls()).isEqualTo(1);
    }

    @Test
    void slowAnswer_givesUpInTime() {
        claude.delay(Duration.ofSeconds(3));
        long start = System.nanoTime();

        assertThat(new ExplanationClient("test-key", MODEL, claude.url(), Duration.ofMillis(300)).ask("s", "d", 2)).isEmpty();

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(claude.calls()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void noKey_neverCalls(String key) {
        assertThat(client(key).ask("s", "d", 2)).isEmpty();
        assertThat(claude.calls()).isZero();
    }

    @Test
    void brokenKey_doesNotStopTheApp_norReachTheLog(CapturedOutput log) {
        assertThat(client("sk-ant-test\u0001bí mật").ask("s", "d", 2)).isEmpty();
        assertThat(log.getAll()).doesNotContain("sk-ant-test").doesNotContain("bí mật");

        assertThat(client(" sk-ant-test\n").ask("s", "d", 2)).isPresent();
        assertThat(claude.lastKey()).isEqualTo("sk-ant-test");
    }

    @Test
    void log_hasNumbers_notContent(CapturedOutput log) {
        ExplanationClient client = client("sk-ant-test");
        client.ask("CHI-DAN", "DU-LIEU", 2);
        assertThat(log.getAll()).contains(MODEL).contains("1500").contains("900").containsPattern("\\d+ ms");

        claude.status(500);
        client.ask("CHI-DAN", "DU-LIEU", 2);

        assertThat(log.getAll()).contains("HTTP 500")
                .doesNotContain("sk-ant-test", "CHI-DAN", "DU-LIEU", "hợp nhau", "LOI-MAY-CHU");
    }
}
