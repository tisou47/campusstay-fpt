package vn.edu.fpt.campusstay.allocation;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.allocation.AllocationService.ClusterView;
import vn.edu.fpt.campusstay.allocation.AllocationService.RoomView;
import vn.edu.fpt.campusstay.allocation.ExplanationClient.Explanation;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.Built;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.PairScore;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.Person;
import vn.edu.fpt.campusstay.allocation.ExplanationPrompt.Question;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Why the people of one previewed room fit together, in Claude's words (slice 32). Reads only: allocation never depends
 * on it. Answers are kept by the content sent, so any later preview of the same room reuses them.
 * Deliberately without a transaction: no database connection may be held while Claude thinks (lát 19).
 */
@Service
public class ExplanationService {

    /** {@code studentIds}: who "Bạn 1", "Bạn 2"… are. {@code explanation}: null when the AI gave none. */
    public record View(List<Long> studentIds, Explanation explanation) {}

    private final AllocationService allocation;
    private final AllocationLoader loader;
    private final ExplanationClient claude;
    private final SettingsService settings;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public ExplanationService(AllocationService allocation, AllocationLoader loader, ExplanationClient claude,
                              SettingsService settings, JdbcClient jdbc, JsonMapper json) {
        this.allocation = allocation;
        this.loader = loader;
        this.claude = claude;
        this.settings = settings;
        this.jdbc = jdbc;
        this.json = json;
    }

    public View explain(long batchId, long roomId) {
        Built room = describe(batchId, roomId);
        String hash = sha256(claude.model() + "\n" + ExplanationPrompt.SYSTEM + "\n" + room.data());
        Optional<Explanation> saved = find(hash);
        if (saved.isEmpty()) {
            Optional<ExplanationClient.Reply> reply = claude.ask(ExplanationPrompt.SYSTEM, room.data(), room.order().size());
            if (reply.isPresent()) {
                // Two clicks at once: both end up with the answer written first.
                jdbc.sql("""
                                INSERT INTO ai_explanations (hash, model, result, input_tokens, output_tokens)
                                VALUES (?, ?, CAST(? AS jsonb), ?, ?) ON CONFLICT (hash) DO NOTHING""")
                        .params(hash, claude.model(), json.writeValueAsString(reply.get().explanation()),
                                reply.get().inputTokens(), reply.get().outputTokens()).update();
                saved = find(hash);
            }
        }
        return new View(room.order(), saved.orElse(null));
    }

    private Optional<Explanation> find(String hash) {
        return jdbc.sql("SELECT result::text FROM ai_explanations WHERE hash = ?").param(hash).query(String.class).optional()
                .map(r -> json.readValue(r, Explanation.class));
    }

    /** Pair scores as the preview shows them, survey answers as they are now. */
    private Built describe(long batchId, long roomId) {
        for (ClusterView c : allocation.get(batchId).result().clusters()) {
            for (RoomView r : c.rooms()) {
                if (r.roomId() == roomId) {
                    return describe(c, r);
                }
            }
        }
        throw BusinessException.notFound();
    }

    private Built describe(ClusterView cluster, RoomView room) {
        List<Question> questions = jdbc.sql("""
                        SELECT code, text, low_label, high_label, weight FROM survey_questions
                        WHERE active ORDER BY sort_order, id""").query(Question.class).list();
        List<Long> ids = Stream.concat(room.occupantIds().stream(), room.newcomerIds().stream()).toList();
        Map<Long, Map<String, Integer>> answers = new HashMap<>();
        jdbc.sql("SELECT id, lifestyle::text AS lifestyle FROM students WHERE id IN (:ids) AND lifestyle IS NOT NULL")
                .param("ids", ids)
                .query((rs, i) -> answers.put(rs.getLong("id"), loader.answers(rs.getString("lifestyle")))).list();
        long surveyed = ids.stream().filter(id -> questions.stream()
                .anyMatch(q -> answers.getOrDefault(id, Map.of()).containsKey(q.code()))).count();
        if (surveyed < 2) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_ENOUGH_SURVEYS",
                    "Cần ít nhất 2 người trong phòng đã làm khảo sát");
        }
        List<Person> people = ids.stream().map(id -> new Person(id, room.occupantIds().contains(id),
                answers.getOrDefault(id, Map.of()))).toList();
        List<PairScore> pairs = cluster.placements().stream().filter(p -> ids.contains(p.studentId()))
                .flatMap(p -> p.pairs().stream().filter(o -> ids.contains(o.otherStudentId())).map(o ->
                        new PairScore(p.studentId(), o.otherStudentId(), o.lifestyle(), o.total(), o.sameCohort(), o.sameMajor())))
                .toList();
        return ExplanationPrompt.build(questions, settings.getInt(SettingKey.MATCH_WEIGHT_LIFESTYLE),
                settings.getInt(SettingKey.MATCH_WEIGHT_COHORT), settings.getInt(SettingKey.MATCH_WEIGHT_MAJOR), people, pairs);
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
