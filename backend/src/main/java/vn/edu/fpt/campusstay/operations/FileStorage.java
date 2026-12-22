package vn.edu.fpt.campusstay.operations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Inspection photos (spec slice 7 §3.2): on disk under {@code app.upload-dir}, named by a random UUID only. The type is
 * read from the first bytes, never from the name or the browser's content type.
 */
@Service
public class FileStorage {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public static final int MAX_PHOTOS = 10;
    /** A student's record: one photo for each of the 17 catalog items, plus the overview photos (slice 17). */
    public static final int MAX_STUDENT_PHOTOS = 25;

    /** Lát 26: photos of one damaged item on a staff checkout review, on top of the general photos. */
    public static final int MAX_ITEM_PHOTOS = 3;

    public record StoredFile(String contentType, byte[] bytes) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final Path dir;

    public FileStorage(JdbcClient jdbc, Clock clock, AuditService audit, @Value("${app.upload-dir}") Path dir) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.dir = dir.toAbsolutePath().normalize();
    }

    @Transactional
    public UUID store(MultipartFile file) {
        return store(file, null);
    }

    /**
     * The only way a photo comes in, so the only place its hash enters the audit log (slice 15 spec 4.2).
     * {@code captureTokenId}: a self-service photo (slice 13 spec 4.2), already checked by the caller.
     */
    @Transactional
    public UUID store(MultipartFile file, Long captureTokenId) {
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
        String sha256 = sha256(bytes);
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
        audit.record("PHOTO_STORE", AuditTarget.photo(id), null, Map.of("sha256", sha256), null);
        return id;
    }

    /** Lower-case hex. */
    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The hash of the file on disk now; empty when it is gone or cannot be read. */
    public Optional<String> storedSha256(UUID id) {
        try {
            return Optional.of(sha256(Files.readAllBytes(dir.resolve(id.toString()))));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * Staff read any file; a student only photos of records and staff reviews on their own bookings, or photos they
     * uploaded themselves (not yet on a record). Anything else is 404.
     */
    public StoredFile load(UUID id, Long studentId) {
        String type = jdbc.sql("SELECT content_type FROM uploaded_files WHERE id = ?").param(id).query(String.class)
                .optional().orElseThrow(BusinessException::notFound);
        if (studentId != null && !jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM inspection_records r JOIN bookings b ON b.id = r.booking_id
                                       WHERE b.student_id = ? AND ? = ANY (r.photo_paths))
                            OR EXISTS (SELECT 1 FROM checkout_reviews r JOIN bookings b ON b.id = r.booking_id
                                       WHERE b.student_id = ? AND ? = ANY (r.photo_paths))
                            OR EXISTS (SELECT 1 FROM uploaded_files f JOIN users u ON u.id = f.uploaded_by
                                       WHERE f.id = ? AND u.student_id = ?)
                            OR EXISTS (SELECT 1 FROM maintenance_request_photos p
                                       JOIN maintenance_requests m ON m.id = p.request_id
                                       JOIN bed_spaces bs ON bs.room_id = m.room_id JOIN bookings b ON b.bed_space_id = bs.id
                                       WHERE p.file_id = ? AND b.student_id = ? AND b.status IN ('CHECKED_IN', 'OVERSTAY'))""")
                .params(studentId, id.toString(), studentId, id.toString(), id, studentId, id, studentId)
                .query(Boolean.class).single()) {
            throw BusinessException.notFound();
        }
        try {
            return new StoredFile(type, Files.readAllBytes(dir.resolve(id.toString())));
        } catch (IOException e) {
            throw BusinessException.notFound();
        }
    }

    /** Photos for a new record: at most {@link #MAX_PHOTOS}, distinct, uploaded, and not already on another record. */
    public String[] requirePhotos(List<UUID> ids) {
        return requirePhotos(ids, MAX_PHOTOS);
    }

    /** A checked room's photos: {@link #requirePhotos(List)}, and not already of another room check or a repair ticket. */
    public void requireCheckPhotos(List<UUID> ids, long runRoomId) {
        String[] paths = requirePhotos(ids);
        if (jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM check_run_photos WHERE file_id::text = ANY (CAST(:paths AS text[])) AND run_room_id <> :room)
                            OR EXISTS (SELECT 1 FROM maintenance_request_photos WHERE file_id::text = ANY (CAST(:paths AS text[])))""")
                .param("paths", paths).param("room", runRoomId).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PHOTO", "Ảnh đã thuộc phòng hoặc phiếu khác",
                    Map.of("photoIds", ids));
        }
    }

    /** A staff checkout review: at most {@link #MAX_PHOTOS} general photos and {@link #MAX_ITEM_PHOTOS} per item, all checked together. */
    public String[] requireReviewPhotos(List<UUID> general, Map<String, List<UUID>> perItem) {
        List<UUID> all = new java.util.ArrayList<>(general == null ? List.of() : general);
        if (all.size() > MAX_PHOTOS) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TOO_MANY_PHOTOS", "Mỗi biên bản tối đa " + MAX_PHOTOS + " ảnh");
        }
        if (perItem != null) {
            for (List<UUID> photos : perItem.values()) {
                if (photos.size() > MAX_ITEM_PHOTOS) {
                    throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TOO_MANY_PHOTOS",
                            "Mỗi món tối đa " + MAX_ITEM_PHOTOS + " ảnh");
                }
                all.addAll(photos);
            }
        }
        return requirePhotos(all, Integer.MAX_VALUE);
    }

    private String[] requirePhotos(List<UUID> ids, int max) {
        List<UUID> list = ids == null ? List.of() : ids;
        if (list.size() > max) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TOO_MANY_PHOTOS",
                    "Mỗi biên bản tối đa " + max + " ảnh");
        }
        String[] paths = list.stream().map(UUID::toString).toArray(String[]::new);
        // Lát 26 dòng 42: a second record taking the same photos waits here, then sees them taken (previews only read).
        if (!TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            jdbc.sql("SELECT id FROM uploaded_files WHERE id::text = ANY (CAST(? AS text[])) ORDER BY id FOR UPDATE").param(paths)
                    .query().listOfRows();
        }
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
        String[] paths = requirePhotos(ids, MAX_STUDENT_PHOTOS);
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
