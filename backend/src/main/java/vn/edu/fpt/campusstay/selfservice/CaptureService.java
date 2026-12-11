package vn.edu.fpt.campusstay.selfservice;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.operations.FileStorage;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * Capture tokens and self-service photos (slice 13 spec 4): one random token per photo, valid a few business minutes,
 * and the server recomputes the SHA-256 of the bytes it got. Every check runs before the file is written; a rejected
 * photo leaves no file, no row, and the token still usable.
 */
@Service
public class CaptureService {

    public record CaptureToken(String token, Instant expiresAt) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;
    private final FileStorage files;
    private final SecureRandom random = new SecureRandom();

    public CaptureService(JdbcClient jdbc, Clock clock, SettingsService settings, FileStorage files) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.files = files;
    }

    @Transactional
    public CaptureToken issue(long studentId, long bookingId, String recordKind) {
        record Own(String status, boolean hasCheckIn) {}
        Own b = jdbc.sql("""
                        SELECT status, EXISTS (SELECT 1 FROM inspection_records r WHERE r.booking_id = bookings.id
                                                   AND r.kind = 'CHECK_IN') AS has_check_in
                        FROM bookings WHERE id = ? AND student_id = ?""")
                .params(bookingId, studentId).query(Own.class).optional().orElseThrow(BusinessException::notFound);
        boolean allowed = b.status().equals("CHECKED_IN") && (recordKind.equals("CHECK_OUT") || !b.hasCheckIn())
                || b.status().equals("OVERSTAY") && recordKind.equals("CHECK_OUT");
        if (!allowed) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Không chụp ảnh biên bản được với booking đang ở trạng thái " + b.status());
        }
        byte[] raw = new byte[16];
        random.nextBytes(raw);
        String token = HexFormat.of().formatHex(raw);
        Instant expires = clock.instant().plus(Duration.ofMinutes(settings.getInt(SettingKey.CAPTURE_TOKEN_MINUTES)));
        jdbc.sql("""
                        INSERT INTO capture_tokens (token, student_id, booking_id, record_kind, expires_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?)""")
                .params(token, studentId, bookingId, recordKind, Timestamp.from(expires), Timestamp.from(clock.instant()))
                .update();
        return new CaptureToken(token, expires);
    }

    @Transactional
    public UUID upload(long studentId, MultipartFile file, String token, String sha256) {
        record Token(long id, long studentId, Instant expiresAt, Instant usedAt) {}
        Token t = jdbc.sql("SELECT id, student_id, expires_at, used_at FROM capture_tokens WHERE token = ? FOR UPDATE")
                .param(token == null ? "" : token).query(Token.class).optional().orElse(null);
        if (t == null || t.studentId() != studentId || t.usedAt() != null || !clock.instant().isBefore(t.expiresAt())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "CAPTURE_TOKEN_INVALID",
                    "Mã chụp không hợp lệ, đã dùng hoặc đã hết hạn: hãy chụp lại");
        }
        String actual;
        try {
            actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.getBytes()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        if (sha256 == null || !actual.equals(sha256.toLowerCase(Locale.ROOT))) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PHOTO_HASH_MISMATCH",
                    "Ảnh nhận được không khớp mã băm: có thể bị sửa trên đường truyền, hãy chụp lại");
        }
        UUID id = files.store(file, actual, t.id());
        jdbc.sql("UPDATE capture_tokens SET used_at = ? WHERE id = ?").params(Timestamp.from(clock.instant()), t.id()).update();
        return id;
    }
}
