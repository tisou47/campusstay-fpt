package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec §3.2 photos and test 2: magic bytes, size, ownership on download, stored names never from the user. */
class FileIT extends OperationsTestBase {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
    static final byte[] WEBP = {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    @Value("${app.upload-dir}") Path uploadDir;

    ResultActions upload(String token, String filename, byte[] bytes) throws Exception {
        return mvc.perform(multipart(API + "/admin/files").file(new MockMultipartFile("file", filename, "image/jpeg", bytes))
                .header("Authorization", token));
    }

    String uploadId(String filename, byte[] bytes) throws Exception {
        return read(upload(staff, filename, bytes).andExpect(status().isCreated()), "$.id");
    }

    @Test
    void jpegPngWebp_accepted_andServedToStaffWithTheirType() throws Exception {
        String jpeg = uploadId("a.jpg", JPEG);
        String png = uploadId("b.png", PNG);
        String webp = uploadId("c.webp", WEBP);
        call(manager, "GET", "/files/" + jpeg, null).andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg")).andExpect(content().bytes(JPEG));
        call(staff, "GET", "/files/" + png, null).andExpect(content().contentType("image/png"));
        call(manager, "GET", "/files/" + webp, null).andExpect(content().contentType("image/webp"));
    }

    /** Slice 15 spec 4.2: the server hashes every photo, staff ones too, and the audit log keeps the hash. */
    @Test
    void staffPhotoHashedAndAudited() throws Exception {
        String id = uploadId("a.jpg", JPEG);
        String sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(JPEG));
        assertThat(jdbc.sql("SELECT sha256 FROM uploaded_files WHERE id::text = ?").param(id).query(String.class).single())
                .isEqualTo(sha);
        assertThat(jdbc.sql("""
                        SELECT target_type || ' ' || target_id || ' ' || (after_state->>'sha256') || ' ' || actor_roles FROM audit_log
                        WHERE action = 'PHOTO_STORE' AND actor_id IS NOT NULL""").query(String.class).single())
                .isEqualTo("PHOTO " + id + " " + sha + " DORM_STAFF");
    }

    @Test
    void textNamedJpg_422() throws Exception {
        upload(staff, "photo.jpg", "hello, not an image".getBytes()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
        upload(staff, "empty.jpg", new byte[0]).andExpect(status().isUnprocessableContent());
        assertThat(count("SELECT count(*) FROM uploaded_files")).isZero();
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'PHOTO_STORE'")).isZero();
    }

    // R5: TC-068
    @Test
    void over5MB_422() throws Exception {
        byte[] big = Arrays.copyOf(JPEG, 5 * 1024 * 1024 + 1);
        upload(staff, "big.jpg", big).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
    }

    // R5: TC-070
    @Test
    void onlyDormStaffUpload() throws Exception {
        upload(bearer(Role.SUPER_ADMIN), "a.jpg", JPEG).andExpect(status().isForbidden());
        long s = student("SE180001", Gender.MALE);
        upload(token(s), "a.jpg", JPEG).andExpect(status().isForbidden());
    }

    @Test
    void storedNameNeverTheUserName() throws Exception {
        String id = uploadId("../../evil.jpg", JPEG);
        Path stored = uploadDir.resolve(id);
        assertThat(stored).exists();
        assertThat(Files.readAllBytes(stored)).isEqualTo(JPEG);
        UUID.fromString(id);
        try (Stream<Path> all = Files.walk(uploadDir.toAbsolutePath().getParent().getParent())) {
            List<String> names = all.map(p -> p.getFileName().toString()).toList();
            assertThat(names).noneMatch(n -> n.contains("evil"));
        }
    }

    @Test
    void studentDownloadsOnlyPhotosOfTheirOwnRecords() throws Exception {
        long owner = student("SE180001", Gender.MALE);
        long other = student("SE180002", Gender.MALE);
        long b = booking(owner, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        String photo = uploadId("p.jpg", JPEG);
        String loose = uploadId("q.jpg", JPEG);
        jdbc.sql("INSERT INTO inspection_records (booking_id, kind, items, photo_paths, created_at) VALUES (?, 'CHECK_IN', '[]', ARRAY[?], now())")
                .params(b, photo).update();

        call(token(owner), "GET", "/files/" + photo, null).andExpect(status().isOk()).andExpect(content().bytes(JPEG));
        call(token(other), "GET", "/files/" + photo, null).andExpect(status().isNotFound());
        call(token(owner), "GET", "/files/" + loose, null).andExpect(status().isNotFound());
        call(staff, "GET", "/files/" + UUID.randomUUID(), null).andExpect(status().isNotFound());
        call(staff, "GET", "/files/not-a-uuid", null).andExpect(status().isBadRequest());
    }

    @org.springframework.beans.factory.annotation.Autowired FileStorage files;
    @org.springframework.beans.factory.annotation.Autowired org.springframework.transaction.support.TransactionTemplate tx;

    /** Lát 26 dòng 42: two records taking the same draft photo at once; the second waits for the first, then is refused. */
    @Test
    void sameDraftPhotosInTwoRecordsAtOnce_onlyOneWins() throws Exception {
        UUID photo = UUID.fromString(uploadId("a.jpg", JPEG));
        long room = room(r4, "101", Gender.MALE);
        long b1 = booking(student("SE180001", Gender.MALE), bed(room, "B1"), fall, "CHECKED_IN");
        long b2 = booking(student("SE180002", Gender.MALE), bed(room, "B2"), fall, "CHECKED_IN");
        java.util.concurrent.CountDownLatch checked = new java.util.concurrent.CountDownLatch(1);

        java.util.function.LongFunction<Runnable> record = booking -> () -> tx.executeWithoutResult(s -> {
            String[] paths = files.requirePhotos(List.of(photo));
            checked.countDown();
            try {
                Thread.sleep(500); // the other one checks meanwhile
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            jdbc.sql("INSERT INTO inspection_records (booking_id, kind, items, photo_paths, created_at) VALUES (?, 'CHECK_IN', '[]', ?, now())")
                    .params(booking, paths).update();
        });
        var first = java.util.concurrent.CompletableFuture.runAsync(record.apply(b1));
        checked.await();
        var second = java.util.concurrent.CompletableFuture.runAsync(record.apply(b2));

        first.get();
        assertThat(second).failsWithin(java.time.Duration.ofSeconds(10))
                .withThrowableOfType(java.util.concurrent.ExecutionException.class)
                .havingCause().isInstanceOf(vn.edu.fpt.campusstay.common.BusinessException.class)
                .withMessageContaining("Ảnh không hợp lệ");
        assertThat(count("SELECT count(*) FROM inspection_records")).isEqualTo(1);
    }
}
