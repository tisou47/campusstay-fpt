package vn.edu.fpt.campusstay.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import vn.edu.fpt.campusstay.allocation.FakeClaude;

import static org.assertj.core.api.Assertions.assertThat;

/** docs/TRIEN-KHAI.md §9 tells the operator which log lines to look for; these are those words. */
@ExtendWith(OutputCaptureExtension.class)
class ClaudeClientTest {

    record Comment(String tomTat) {}

    @Test
    void logLines_areTheOnesTheGuideNames(CapturedOutput log) throws Exception {
        new ClaudeClient("", "m", "http://localhost");
        assertThat(log.getAll()).contains("ANTHROPIC_API_KEY is empty: AI explanations are off");

        try (FakeClaude claude = new FakeClaude()) {
            ClaudeClient client = new ClaudeClient("test-key", "m", claude.url());
            claude.replyText("{\"tomTat\":\"Ổn.\"}", "end_turn");
            client.ask(Comment.class, "s", "d", c -> c, c -> true);
            assertThat(log.getAll()).contains("AI comment from m");
            client.ask(Comment.class, "s", "d", c -> c, c -> false);
            assertThat(log.getAll()).contains("No AI comment: unusable answer");
        }
    }
}
