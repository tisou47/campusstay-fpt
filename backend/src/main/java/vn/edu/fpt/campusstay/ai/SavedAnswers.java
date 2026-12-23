package vn.edu.fpt.campusstay.ai;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.ai.ClaudeClient.Reply;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Claude's answers kept by the content sent, so the same question is paid for once.
 * Deliberately without a transaction: no database connection may be held while Claude thinks (lát 19).
 */
@Component
public class SavedAnswers {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public SavedAnswers(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** The saved answer to {@code system} and {@code data}, else the one {@code ask} gives now; empty when it gives none. */
    public <T> Optional<T> get(Class<T> type, String model, String system, String data, Supplier<Optional<Reply<T>>> ask) {
        String hash = sha256(model + "\n" + system + "\n" + data);
        Optional<T> saved = find(type, hash);
        if (saved.isPresent()) {
            return saved;
        }
        Optional<Reply<T>> reply = ask.get();
        if (reply.isEmpty()) {
            return Optional.empty();
        }
        // Two clicks at once: both end up with the answer written first.
        jdbc.sql("""
                        INSERT INTO ai_explanations (hash, model, result, input_tokens, output_tokens)
                        VALUES (?, ?, CAST(? AS jsonb), ?, ?) ON CONFLICT (hash) DO NOTHING""")
                .params(hash, model, json.writeValueAsString(reply.get().answer()),
                        reply.get().inputTokens(), reply.get().outputTokens()).update();
        return find(type, hash);
    }

    private <T> Optional<T> find(Class<T> type, String hash) {
        return jdbc.sql("SELECT result::text FROM ai_explanations WHERE hash = ?").param(hash).query(String.class).optional()
                .map(r -> json.readValue(r, type));
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
