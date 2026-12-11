package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 4, design §11: one-use capture tokens and server-side SHA-256. */
class CapturePhotoIT extends SelfServiceTestBase {

    long room;
    long a;
    long bookingA;

    void setUp() {
        room = room(r4, "101", Gender.MALE);
        a = student("SE130001", Gender.MALE);
        bookingA = booking(a, bed(room, "B1"), fall, "CHECKED_IN");
    }

    void setUpWith(String status) {
        setUp();
        jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(status, bookingA).update();
    }

    String token(long studentId, long bookingId, String kind) throws Exception {
        return read(call(token(studentId), "POST", "/me/capture-tokens",
                "{\"bookingId\":%d,\"recordKind\":\"%s\"}".formatted(bookingId, kind)).andExpect(status().isCreated()), "$.token");
    }

    ResultActions upload(long studentId, byte[] bytes, String token, String sha) throws Exception {
        return mvc.perform(multipart(API + "/me/photos").file(new MockMultipartFile("file", "p.jpg", "image/jpeg", bytes))
                .param("token", token).param("sha256", sha).header("Authorization", token(studentId)));
    }

    long filesOnDisk() throws Exception {
        Path dir = Path.of("target/test-uploads");
        if (!Files.exists(dir)) {
            return 0;
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.count();
        }
    }

    @Test
    void happyPath() throws Exception {
        setUp();
        String t = token(a, bookingA, "CHECK_IN");
        String id = read(upload(a, jpeg(1), t, sha(jpeg(1)).toUpperCase()).andExpect(status().isCreated()), "$.id");
        Map<String, Object> row = jdbc.sql("SELECT sha256, captured_at FROM uploaded_files WHERE id::text = ?").param(id)
                .query().singleRow();
        assertThat(row.get("sha256")).isEqualTo(sha(jpeg(1)));
        assertThat(((java.sql.Timestamp) row.get("captured_at")).toInstant()).isEqualTo(NOW);
        assertThat(count("SELECT count(*) FROM capture_tokens WHERE token = ? AND used_at IS NOT NULL", t)).isEqualTo(1);
        // the student reads back their own photo, not yet on a record
        call(token(a), "GET", "/files/" + id, null).andExpect(status().isOk());
    }

    @Test
    void wrongHash() throws Exception {
        setUp();
        String t = token(a, bookingA, "CHECK_IN");
        long before = filesOnDisk();
        upload(a, jpeg(1), t, sha(jpeg(2))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PHOTO_HASH_MISMATCH"));
        assertThat(count("SELECT count(*) FROM uploaded_files")).isZero();
        assertThat(filesOnDisk()).isEqualTo(before);
        assertThat(count("SELECT count(*) FROM capture_tokens WHERE token = ? AND used_at IS NULL", t)).isEqualTo(1);
        upload(a, jpeg(1), t, sha(jpeg(1))).andExpect(status().isCreated());
    }

    @Test
    void expiredToken() throws Exception {
        setUp();
        String t = token(a, bookingA, "CHECK_IN");
        clock.set(NOW.plus(Duration.ofMinutes(6)));
        upload(a, jpeg(1), t, sha(jpeg(1))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CAPTURE_TOKEN_INVALID"));
    }

    @Test
    void reusedToken() throws Exception {
        setUp();
        String t = token(a, bookingA, "CHECK_IN");
        upload(a, jpeg(1), t, sha(jpeg(1))).andExpect(status().isCreated());
        upload(a, jpeg(2), t, sha(jpeg(2))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CAPTURE_TOKEN_INVALID"));
    }

    @Test
    void otherStudentsToken() throws Exception {
        setUp();
        long b = student("SE130002", Gender.MALE);
        booking(b, bed(room, "B2"), fall, "CHECKED_IN");
        String t = token(a, bookingA, "CHECK_IN");
        upload(b, jpeg(1), t, sha(jpeg(1))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CAPTURE_TOKEN_INVALID"));
        upload(a, jpeg(1), "nope", sha(jpeg(1))).andExpect(jsonPath("$.code").value("CAPTURE_TOKEN_INVALID"));
    }

    @Test
    void tokenRules() throws Exception {
        setUp();
        long b = student("SE130002", Gender.MALE);
        String body = "{\"bookingId\":%d,\"recordKind\":\"CHECK_IN\"}".formatted(bookingA);
        call(token(b), "POST", "/me/capture-tokens", body).andExpect(status().isNotFound());
        jdbc.sql("UPDATE bookings SET status = 'ASSIGNED' WHERE id = ?").param(bookingA).update();
        call(token(a), "POST", "/me/capture-tokens", body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_PENDING' WHERE id = ?").param(bookingA).update();
        call(token(a), "POST", "/me/capture-tokens", body.replace("CHECK_IN", "CHECK_OUT")).andExpect(status().isConflict());
        call(token(a), "POST", "/me/capture-tokens", body.replace("CHECK_IN", "X")).andExpect(status().isBadRequest());
    }

    @Test
    void notAnImage() throws Exception {
        setUp();
        String t = token(a, bookingA, "CHECK_IN");
        byte[] text = "not an image".getBytes();
        upload(a, text, t, sha(text)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
        assertThat(count("SELECT count(*) FROM capture_tokens WHERE token = ? AND used_at IS NULL", t)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM uploaded_files")).isZero();
    }

    /** A minimal JPEG header followed by a distinguishing byte. */
    static byte[] jpeg(int n) {
        return new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, (byte) n};
    }

    static String sha(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
