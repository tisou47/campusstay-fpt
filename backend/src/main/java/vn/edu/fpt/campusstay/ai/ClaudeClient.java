package vn.edu.fpt.campusstay.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredOutputConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * One question to Claude, answered in the shape of a record. The answers only inform staff, so whatever goes wrong
 * (no key, slow, refused, unusable text) gives an empty result and the caller carries on without it.
 */
@Component
public class ClaudeClient {

    public record Reply<T>(T answer, long inputTokens, long outputTokens) {}

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final long MAX_TOKENS = 4000; // Claude's thinking counts too

    private final String model;
    private final AnthropicClient claude; // null: AI is off

    @Autowired
    public ClaudeClient(@Value("${app.ai.key:}") String key, @Value("${app.ai.model:}") String model,
                        @Value("${app.ai.url:}") String url) {
        this(key, model, url, TIMEOUT);
    }

    public ClaudeClient(String key, String model, String url, Duration timeout) {
        this.model = model;
        this.claude = connect(key.strip(), url, timeout);
    }

    private static AnthropicClient connect(String key, String url, Duration timeout) {
        if (key.isEmpty()) {
            log.info("ANTHROPIC_API_KEY is empty: AI explanations are off");
            return null;
        }
        try {
            return AnthropicOkHttpClient.builder().apiKey(key).baseUrl(url).timeout(timeout).maxRetries(0).build();
        } catch (RuntimeException e) {
            // Only the type: the message could quote the key.
            log.error("Could not set up the Claude client ({}): AI explanations are off", e.getClass().getSimpleName());
            return null;
        }
    }

    public String model() {
        return model;
    }

    /** {@code type}: its field names are the JSON schema Claude must fill in. {@code clean} runs before {@code usable}. */
    public <T> Optional<Reply<T>> ask(Class<T> type, String system, String data, UnaryOperator<T> clean, Predicate<T> usable) {
        if (claude == null) {
            return Optional.empty();
        }
        String what = type.getSimpleName().toLowerCase(Locale.ROOT); // docs/TRIEN-KHAI.md greps "AI explanation", "AI comment"
        long start = System.nanoTime();
        try {
            StructuredMessage<T> answer = claude.messages().create(MessageCreateParams.builder()
                    .model(model).maxTokens(MAX_TOKENS).system(system).addUserMessage(data)
                    .outputConfig(StructuredOutputConfig.<T>builder().format(type).effort(OutputConfig.Effort.LOW).build())
                    .build());
            long in = answer.usage().inputTokens();
            long out = answer.usage().outputTokens();
            StopReason stop = answer.stopReason().orElse(null);
            if (!StopReason.END_TURN.equals(stop)) {
                log.warn("No AI {}: {} stopped with {}, {} tokens in, {} out, {} ms", what, model, stop, in, out, since(start));
                return Optional.empty();
            }
            T text = clean.apply(answer.content().stream().flatMap(b -> b.text().stream()).findFirst().orElseThrow().text());
            if (!usable.test(text)) {
                log.warn("No AI {}: unusable answer from {}, {} tokens in, {} out, {} ms", what, model, in, out, since(start));
                return Optional.empty();
            }
            log.info("AI {} from {}: {} tokens in, {} out, {} ms", what, model, in, out, since(start));
            return Optional.of(new Reply<>(text, in, out));
        } catch (RuntimeException e) {
            // Only the type and status: the message could quote the key, the data or the server's answer.
            log.warn("No AI {} from {}: {}{}, {} ms", what, model, e.getClass().getSimpleName(),
                    e instanceof AnthropicServiceException http ? " HTTP " + http.statusCode() : "", since(start));
            return Optional.empty();
        }
    }

    private static long since(long start) {
        return Duration.ofNanos(System.nanoTime() - start).toMillis();
    }

    public static String clean(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC).strip();
    }

    public static List<String> clean(List<String> points) {
        return points.stream().map(ClaudeClient::clean).toList();
    }

    /** Neither empty nor longer than {@code max}. */
    public static boolean fits(String s, int max) {
        return !s.isEmpty() && s.length() <= max;
    }
}
