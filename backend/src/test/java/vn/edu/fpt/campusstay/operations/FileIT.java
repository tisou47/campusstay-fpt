package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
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
        call(accountant, "GET", "/files/" + webp, null).andExpect(content().contentType("image/webp"));
    }

    @Test
    void textNamedJpg_422() throws Exception {
        upload(staff, "photo.jpg", "hello, not an image".getBytes()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
        upload(staff, "empty.jpg", new byte[0]).andExpect(status().isUnprocessableContent());
        assertThat(count("SELECT count(*) FROM uploaded_files")).isZero();
    }

    @Test
    void over5MB_422() throws Exception {
        byte[] big = Arrays.copyOf(JPEG, 5 * 1024 * 1024 + 1);
        upload(staff, "big.jpg", big).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FILE"));
    }

    @Test
    void onlyDormStaffUpload() throws Exception {
        upload(accountant, "a.jpg", JPEG).andExpect(status().isForbidden());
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
}
