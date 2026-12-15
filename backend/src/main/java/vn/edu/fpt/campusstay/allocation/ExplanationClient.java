package vn.edu.fpt.campusstay.allocation;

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
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * One question to Claude about one room (slice 32). The answer only informs the manager, so whatever goes wrong
 * (no key, slow, refused, unusable text) gives an empty result and the allocation runs on.
 */
@Component
public class ExplanationClient {

    /** The field names are the JSON schema Claude must fill in. */
    public record Explanation(String tomTat, List<String> diemHop, List<String> canLuuY) {}

    public record Reply(Explanation explanation, long inputTokens, long outputTokens) {}

    private static final Logger log = LoggerFactory.getLogger(ExplanationClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final long MAX_TOKENS = 4000; // Claude's thinking counts too
    private static final int MAX_SUMMARY = 400;
    private static final int MAX_POINTS = 3;
    private static final int MAX_POINT = 160;
    private static final Pattern PERSON = Pattern.compile("(?iU)bạn\\s*(\\d+)");

    private final String model;
    private final AnthropicClient claude; // null: AI is off

    @Autowired
    public ExplanationClient(@Value("${app.ai.key:}") String key, @Value("${app.ai.model:}") String model,
                             @Value("${app.ai.url:}") String url) {
        this(key, model, url, TIMEOUT);
    }

    ExplanationClient(String key, String model, String url, Duration timeout) {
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

    /** {@code people}: how many were described, so the answer may name "Bạn 1" to "Bạn {people}" only. */
    public Optional<Reply> ask(String system, String data, int people) {
        if (claude == null) {
            return Optional.empty();
        }
        long start = System.nanoTime();
        try {
            StructuredMessage<Explanation> answer = claude.messages().create(MessageCreateParams.builder()
                    .model(model).maxTokens(MAX_TOKENS).system(system).addUserMessage(data)
                    .outputConfig(StructuredOutputConfig.<Explanation>builder()
                            .format(Explanation.class).effort(OutputConfig.Effort.LOW).build())
                    .build());
            long in = answer.usage().inputTokens();
            long out = answer.usage().outputTokens();
            StopReason stop = answer.stopReason().orElse(null);
            if (!StopReason.END_TURN.equals(stop)) {
                log.warn("No AI explanation: {} stopped with {}, {} tokens in, {} out, {} ms", model, stop, in, out, since(start));
                return Optional.empty();
            }
            Explanation text = clean(answer.content().stream().flatMap(b -> b.text().stream()).findFirst().orElseThrow().text());
            if (!usable(text, people)) {
                log.warn("No AI explanation: unusable answer from {}, {} tokens in, {} out, {} ms", model, in, out, since(start));
                return Optional.empty();
            }
            log.info("AI explanation from {}: {} tokens in, {} out, {} ms", model, in, out, since(start));
            return Optional.of(new Reply(text, in, out));
        } catch (RuntimeException e) {
            // Only the type and status: the message could quote the key, the data or the server's answer.
            log.warn("No AI explanation from {}: {}{}, {} ms", model, e.getClass().getSimpleName(),
                    e instanceof AnthropicServiceException http ? " HTTP " + http.statusCode() : "", since(start));
            return Optional.empty();
        }
    }

    private static long since(long start) {
        return Duration.ofNanos(System.nanoTime() - start).toMillis();
    }

    private static Explanation clean(Explanation e) {
        return new Explanation(clean(e.tomTat()), e.diemHop().stream().map(ExplanationClient::clean).toList(),
                e.canLuuY().stream().map(ExplanationClient::clean).toList());
    }

    private static String clean(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC).strip();
    }

    private static boolean usable(Explanation e, int people) {
        return fits(e.tomTat(), MAX_SUMMARY)
                && Stream.of(e.diemHop(), e.canLuuY()).allMatch(points ->
                        points.size() <= MAX_POINTS && points.stream().allMatch(p -> fits(p, MAX_POINT)))
                && Stream.of(Stream.of(e.tomTat()), e.diemHop().stream(), e.canLuuY().stream()).flatMap(s -> s)
                        .allMatch(s -> namesOnly(s, people));
    }

    private static boolean fits(String s, int max) {
        return !s.isEmpty() && s.length() <= max;
    }

    private static boolean namesOnly(String s, int people) {
        Matcher m = PERSON.matcher(s);
        while (m.find()) {
            if (m.group(1).length() > 3 || Integer.parseInt(m.group(1)) < 1 || Integer.parseInt(m.group(1)) > people) {
                return false;
            }
        }
        return true;
    }
}
