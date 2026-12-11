package vn.edu.fpt.campusstay.operations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Inspection photos (spec slice 7 §3.2): on disk under {@code app.upload-dir}, named by a random UUID only. The type is
 * read from the first bytes, never from the name or the browser's content type.
 */
@Service
public class FileStorage {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public static final int MAX_PHOTOS = 10;

    public record StoredFile(String contentType, byte[] bytes) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final Path dir;

    public FileStorage(JdbcClient jdbc, Clock clock, @Value("${app.upload-dir}") Path dir) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.dir = dir.toAbsolutePath().normalize();
    }

    public UUID store(MultipartFile file) {
        return store(file, null, null);
    }

    /** {@code sha256}, {@code captureTokenId}: a self-service photo (slice 13 spec 4.2), already checked by the caller. */
    public UUID store(MultipartFile file, String sha256, Long captureTokenId) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw invalid("Ảnh phải có dung lượng từ 1 byte tới 5 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String type = imageType(bytes);
        if (type == null) {
            throw invalid("Chỉ nhận ảnh JPEG, PNG hoặc WebP");
        }
        UUID id = UUID.randomUUID();
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(id.toString()), bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        jdbc.sql("""
                        INSERT INTO uploaded_files (id, content_type, size_bytes, uploaded_by, created_at, sha256, captured_at,
                            capture_token_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(id, type, bytes.length, CurrentUser.id(), Timestamp.from(clock.instant()), sha256,
                        captureTokenId == null ? null : Timestamp.from(clock.instant()), captureTokenId).update();
        return id;
    }

    /**
     * Staff read any file; a student only photos of records on their own bookings, or photos they uploaded themselves
     * (not yet on a record). Anything else is 404.
     */
    public StoredFile load(UUID id, Long studentId) {
        String type = jdbc.sql("SELECT content_type FROM uploaded_files WHERE id = ?").param(id).query(String.class)
                .optional().orElseThrow(BusinessException::notFound);
        if (studentId != null && !jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM inspection_records r JOIN bookings b ON b.id = r.booking_id
                                       WHERE b.student_id = ? AND ? = ANY (r.photo_paths))
                            OR EXISTS (SELECT 1 FROM uploaded_files f JOIN users u ON u.id = f.uploaded_by
                                       WHERE f.id = ? AND u.student_id = ?)""")
                .params(studentId, id.toString(), id, studentId).query(Boolean.class).single()) {
            throw BusinessException.notFound();
        }
        try {
            return new StoredFile(type, Files.readAllBytes(dir.resolve(id.toString())));
        } catch (IOException e) {
            throw BusinessException.notFound();
        }
    }

    /** Photos for a new record: at most 10, distinct, uploaded, and not already on another record. */
    public String[] requirePhotos(List<UUID> ids) {
        List<UUID> list = ids == null ? List.of() : ids;
        if (list.size() > MAX_PHOTOS) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TOO_MANY_PHOTOS",
                    "Mỗi biên bản tối đa " + MAX_PHOTOS + " ảnh");
        }
        String[] paths = list.stream().map(UUID::toString).toArray(String[]::new);
        boolean ok = new HashSet<>(list).size() == list.size()
                && jdbc.sql("SELECT count(*) FROM uploaded_files WHERE id::text = ANY (CAST(? AS text[]))").param(paths).query(Long.class).single() == list.size()
                && !jdbc.sql("SELECT EXISTS (SELECT 1 FROM inspection_records WHERE photo_paths && CAST(? AS text[]))").param(paths)
                .query(Boolean.class).single();
        if (!ok) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PHOTO",
                    "Ảnh không hợp lệ: trùng, không tồn tại hoặc đã thuộc biên bản khác", Map.of("photoIds", list));
        }
        return paths;
    }

    /**
     * Slice 13 spec 5.2: {@link #requirePhotos}, and every photo was taken with a capture token of this very booking
     * and record kind.
     */
    public String[] requireCapturedPhotos(List<UUID> ids, long bookingId, String recordKind) {
        String[] paths = requirePhotos(ids);
        long captured = jdbc.sql("""
                        SELECT count(*) FROM uploaded_files f JOIN capture_tokens t ON t.id = f.capture_token_id
                        WHERE f.id::text = ANY (CAST(? AS text[])) AND t.booking_id = ? AND t.record_kind = ?""")
                .params(paths, bookingId, recordKind).query(Long.class).single();
        if (captured != paths.length) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PHOTO",
                    "Ảnh phải được chụp trong ứng dụng cho đúng biên bản này", Map.of("photoIds", ids));
        }
        return paths;
    }

    static String imageType(byte[] b) {
        if (starts(b, 0, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (starts(b, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (starts(b, 0, 'R', 'I', 'F', 'F') && starts(b, 8, 'W', 'E', 'B', 'P')) {
            return "image/webp";
        }
        return null;
    }

    private static boolean starts(byte[] b, int offset, int... magic) {
        if (b.length < offset + magic.length) {
            return false;
        }
        return Arrays.equals(Arrays.copyOfRange(b, offset, offset + magic.length),
                toBytes(magic));
    }

    private static byte[] toBytes(int[] values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_FILE", message);
    }
}
