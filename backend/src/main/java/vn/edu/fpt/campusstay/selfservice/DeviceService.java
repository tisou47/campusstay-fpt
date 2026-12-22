package vn.edu.fpt.campusstay.selfservice;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.edu.fpt.campusstay.common.PushClient;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** The students' phones (slice 18). Pushes leave one by one on their own thread, so no request waits for Google. */
// shortcut: the queue lives in memory, so pushes still waiting at a restart are lost (BA 7.2 A); the in-app list keeps them.
@Service
public class DeviceService {

    private static final Logger log = LoggerFactory.getLogger(DeviceService.class);

    /** FCM refuses a message over 4 KB; the whole text is in the app. */
    private static final int MAX_BODY = 500;

    private final JdbcClient jdbc;
    private final PushClient client;
    private final ExecutorService queue = Executors.newSingleThreadExecutor(r -> new Thread(r, "push"));

    public DeviceService(JdbcClient jdbc, PushClient client) {
        this.jdbc = jdbc;
        this.client = client;
    }

    /** The phone now belongs to this student, whoever used it before. */
    public void register(long studentId, String token) {
        jdbc.sql("""
                        INSERT INTO device_tokens (token, student_id)
                        SELECT CAST(? AS text), id FROM students WHERE id = ? AND erased_at IS NULL FOR KEY SHARE
                        ON CONFLICT (token) DO UPDATE SET student_id = excluded.student_id, updated_at = now()""")
                .params(token, studentId).update();
    }

    void push(long studentId, String title, String body) {
        if (client.enabled()) {
            String shown = body.codePointCount(0, body.length()) <= MAX_BODY ? body
                    : body.substring(0, body.offsetByCodePoints(0, MAX_BODY)) + "…";
            queue.execute(() -> pushNow(studentId, title, shown));
        }
    }

    private void pushNow(long studentId, String title, String body) {
        try {
            List<String> phones = jdbc.sql("SELECT token FROM device_tokens WHERE student_id = ? ORDER BY token")
                    .param(studentId).query(String.class).list();
            for (String phone : phones) {
                if (client.send(phone, title, body) == PushClient.Result.UNREGISTERED) {
                    jdbc.sql("DELETE FROM device_tokens WHERE token = ?").param(phone).update();
                }
            }
        } catch (RuntimeException e) {
            log.error("Could not push \"{}\" to student {}", title, studentId, e);
        }
    }

    @PreDestroy
    void stop() throws InterruptedException {
        queue.shutdown();
        if (!queue.awaitTermination(5, TimeUnit.SECONDS)) {
            log.warn("Stopped with {} pushes not sent", queue.shutdownNow().size());
        }
    }
}
