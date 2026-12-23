package vn.edu.fpt.campusstay.allocation;

import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Slice 32: a local stand-in for Claude's Messages API, so no test needs the network or a key. */
public class FakeClaude implements AutoCloseable {

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final ExplanationClient.Explanation GOOD = new ExplanationClient.Explanation(
            "Bạn 1 và Bạn 2 hợp nhau.", List.of("Cùng ngủ sớm"), List.of("Bạn 2 hay mở nhạc"));

    private final HttpServer server;
    private final ExecutorService threads = Executors.newCachedThreadPool();
    private int calls;
    private JsonNode lastBody;
    private String lastKey;
    private int status = 200;
    private String text;
    private String stopReason;
    private Duration delay = Duration.ZERO;
    private Runnable onRequest = () -> {};

    public FakeClaude() throws IOException {
        reset();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(threads);
        server.createContext("/v1/messages", x -> {
            JsonNode body = JSON.readTree(x.getRequestBody().readAllBytes());
            int code;
            byte[] answer;
            Duration wait;
            synchronized (this) {
                calls++;
                lastBody = body;
                lastKey = x.getRequestHeaders().getFirst("Authorization").replace("Bearer ", "");
                onRequest.run();
                code = status;
                wait = delay;
                answer = JSON.writeValueAsBytes(code == 200
                        ? Map.of("id", "msg_1", "type", "message", "role", "assistant", "model", "claude-haiku-5-5",
                                "content", List.of(Map.of("type", "thinking", "thinking", "", "signature", "s"),
                                        Map.of("type", "text", "text", text)),
                                "stop_reason", stopReason, "usage", Map.of("input_tokens", 1500, "output_tokens", 900))
                        : Map.of("type", "error", "error", Map.of("type", "api_error", "message", "LOI-MAY-CHU")));
            }
            try {
                Thread.sleep(wait);
                x.getResponseHeaders().add("Content-Type", "application/json");
                x.sendResponseHeaders(code, answer.length);
                x.getResponseBody().write(answer);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                x.close();
            }
        });
        server.start();
    }

    /** Back to a good answer and no calls. */
    public synchronized void reset() {
        calls = 0;
        lastBody = null;
        lastKey = null;
        status = 200;
        delay = Duration.ZERO;
        onRequest = () -> {};
        reply(GOOD);
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public synchronized int calls() {
        return calls;
    }

    public synchronized JsonNode lastBody() {
        return lastBody;
    }

    public synchronized String lastKey() {
        return lastKey;
    }

    public void reply(ExplanationClient.Explanation explanation) {
        replyText(JSON.writeValueAsString(explanation), "end_turn");
    }

    public synchronized void replyText(String text, String stopReason) {
        this.status = 200;
        this.text = text;
        this.stopReason = stopReason;
    }

    public synchronized void status(int status) {
        this.status = status;
    }

    public synchronized void delay(Duration delay) {
        this.delay = delay;
    }

    /** Runs while the caller waits, before the answer is made, one request at a time. */
    public synchronized void onRequest(Runnable hook) {
        this.onRequest = hook;
    }

    @Override
    public void close() {
        server.stop(0);
        threads.shutdownNow();
    }
}
