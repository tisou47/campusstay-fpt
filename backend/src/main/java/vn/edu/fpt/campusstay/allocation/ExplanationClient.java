package vn.edu.fpt.campusstay.allocation;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.ai.ClaudeClient;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static vn.edu.fpt.campusstay.ai.ClaudeClient.clean;
import static vn.edu.fpt.campusstay.ai.ClaudeClient.fits;

/** One question to Claude about one room (slice 32), and what makes its answer usable. */
@Component
public class ExplanationClient {

    /** The field names are the JSON schema Claude must fill in. */
    public record Explanation(String tomTat, List<String> diemHop, List<String> canLuuY) {}

    public record Reply(Explanation explanation, long inputTokens, long outputTokens) {}

    private static final int MAX_SUMMARY = 400;
    private static final int MAX_POINTS = 3;
    private static final int MAX_POINT = 160;
    private static final Pattern PERSON = Pattern.compile("(?iU)bạn\\s*(\\d+)");

    private final ClaudeClient claude;

    @Autowired
    public ExplanationClient(ClaudeClient claude) {
        this.claude = claude;
    }

    ExplanationClient(String key, String model, String url) {
        this(new ClaudeClient(key, model, url));
    }

    ExplanationClient(String key, String model, String url, Duration timeout) {
        this(new ClaudeClient(key, model, url, timeout));
    }

    public String model() {
        return claude.model();
    }

    /** {@code people}: how many were described, so the answer may name "Bạn 1" to "Bạn {people}" only. */
    public Optional<Reply> ask(String system, String data, int people) {
        return claude.ask(Explanation.class, system, data,
                        e -> new Explanation(clean(e.tomTat()), clean(e.diemHop()), clean(e.canLuuY())), e -> usable(e, people))
                .map(r -> new Reply(r.answer(), r.inputTokens(), r.outputTokens()));
    }

    private static boolean usable(Explanation e, int people) {
        return fits(e.tomTat(), MAX_SUMMARY)
                && Stream.of(e.diemHop(), e.canLuuY()).allMatch(points ->
                        points.size() <= MAX_POINTS && points.stream().allMatch(p -> fits(p, MAX_POINT)))
                && Stream.of(Stream.of(e.tomTat()), e.diemHop().stream(), e.canLuuY().stream()).flatMap(s -> s)
                        .allMatch(s -> namesOnly(s, people));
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
