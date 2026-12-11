package vn.edu.fpt.campusstay.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.operations.FileStorage;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Integrity check of the audit log (slice 15 spec 5): content, links, tail, and photo files on disk. A failure only
 * warns (BA 8.2 A).
 */
@Service
public class AuditCheckService {

    private static final Logger log = LoggerFactory.getLogger(AuditCheckService.class);

    /** {@code auditId}: the PHOTO_STORE row; {@code problem}: MISSING or CHANGED. */
    public record BadPhoto(String photoId, long auditId, String problem) {}

    /**
     * {@code checkedBy}: email, null for the daily job. {@code errorKind}: CONTENT, LINK, TAIL or PHOTO; {@code brokenId}
     * the first broken row (LINK: the row right after the gap; TAIL: the last row seen by the last check whose rows were fine), null for PHOTO.
     */
    public record CheckView(long id, Instant checkedAt, String checkedBy, long rowCount, Long lastId, String lastHash,
                            long photoCount, long oldPhotoCount, boolean passed, Long brokenId, String errorKind,
                            List<BadPhoto> badPhotos) {}

    private record Chain(long rowCount, Long lastId, String lastHash, Long badContent, Long badLink) {}

    private record Mark(Long lastId, String lastHash) {}

    private record Photo(long id, String targetId, String sha256) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final FileStorage files;

    public AuditCheckService(JdbcClient jdbc, JsonMapper json, FileStorage files) {
        this.jdbc = jdbc;
        this.json = json;
        this.files = files;
    }

    @Transactional
    public CheckView run(Long checkedBy) {
        // One statement, so one snapshot: rows committed while it runs cannot look like a broken chain.
        Chain chain = jdbc.sql("""
                        SELECT count(*) AS row_count, max(id) AS last_id,
                               (SELECT hash FROM audit_log ORDER BY id DESC LIMIT 1) AS last_hash,
                               min(id) FILTER (WHERE hash IS DISTINCT FROM actual) AS bad_content,
                               min(id) FILTER (WHERE prev_hash IS DISTINCT FROM expected_prev) AS bad_link
                        FROM (SELECT id, hash::text AS hash, prev_hash::text AS prev_hash,
                                     lag(hash::text, 1, repeat('0', 64)) OVER (ORDER BY id) AS expected_prev,
                                     audit_log_hash(id, occurred_at, actor_id, actor_roles, action, target_type, target_id,
                                                    before_state, after_state, reason, prev_hash) AS actual
                              FROM audit_log) c""")
                .query(Chain.class).single();
        Long brokenId = null;
        String kind = null;
        if (chain.badContent() != null && (chain.badLink() == null || chain.badContent() <= chain.badLink())) {
            brokenId = chain.badContent();
            kind = "CONTENT";
        } else if (chain.badLink() != null) {
            brokenId = chain.badLink();
            kind = "LINK";
        } else {
            // The chain alone cannot show that its last rows were cut off, or that all of it was recomputed.
            // A PHOTO failure also means the rows were fine: one photo lost for good must not freeze the mark.
            Mark mark = jdbc.sql("""
                            SELECT last_id, last_hash FROM audit_checks
                            WHERE (passed OR error_kind = 'PHOTO') AND last_id IS NOT NULL ORDER BY id DESC LIMIT 1""")
                    .query(Mark.class).optional().orElse(null);
            if (mark != null && !jdbc.sql("SELECT EXISTS (SELECT 1 FROM audit_log WHERE id = ? AND hash = ?)")
                    .params(mark.lastId(), mark.lastHash()).query(Boolean.class).single()) {
                brokenId = mark.lastId();
                kind = "TAIL";
            }
        }

        // Against the log, not uploaded_files: that table can be edited.
        List<Photo> photos = jdbc.sql("""
                        SELECT id, target_id, after_state->>'sha256' AS sha256 FROM audit_log WHERE action = 'PHOTO_STORE' ORDER BY id""")
                .query(Photo.class).list();
        List<BadPhoto> bad = new ArrayList<>();
        for (Photo p : photos) {
            Optional<String> stored = stored(p.targetId());
            if (stored.isEmpty() || !stored.get().equals(p.sha256())) {
                bad.add(new BadPhoto(p.targetId(), p.id(), stored.isEmpty() ? "MISSING" : "CHANGED"));
            }
        }
        if (kind == null && !bad.isEmpty()) {
            kind = "PHOTO";
        }
        long oldPhotos = jdbc.sql("""
                        SELECT count(*) FROM uploaded_files f WHERE NOT EXISTS (SELECT 1 FROM audit_log a
                            WHERE a.target_type = 'PHOTO' AND a.target_id = f.id::text AND a.action = 'PHOTO_STORE')""")
                .query(Long.class).single();
        jdbc.sql("""
                        INSERT INTO audit_checks (checked_by, row_count, last_id, last_hash, photo_count, old_photo_count, passed,
                            broken_id, error_kind, bad_photos) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))""")
                .params(checkedBy, chain.rowCount(), chain.lastId(), chain.lastHash(), photos.size(), oldPhotos, kind == null,
                        brokenId, kind, json.writeValueAsString(bad)).update();
        if (kind != null) {
            log.error("Audit log check failed: {} at row {}, bad photos {}", kind, brokenId, bad);
        }
        return latest().orElseThrow();
    }

    /** A tampered target id may be anything: only a UUID ever names a file. */
    private Optional<String> stored(String photoId) {
        if (photoId == null) {
            return Optional.empty();
        }
        try {
            return files.storedSha256(UUID.fromString(photoId));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Transactional(readOnly = true)
    public Optional<CheckView> latest() {
        return jdbc.sql("""
                        SELECT c.*, u.email FROM audit_checks c LEFT JOIN users u ON u.id = c.checked_by
                        ORDER BY c.id DESC LIMIT 1""")
                .query((rs, i) -> new CheckView(rs.getLong("id"), rs.getTimestamp("checked_at").toInstant(), rs.getString("email"),
                        rs.getLong("row_count"), rs.getObject("last_id", Long.class), rs.getString("last_hash"),
                        rs.getLong("photo_count"), rs.getLong("old_photo_count"), rs.getBoolean("passed"),
                        rs.getObject("broken_id", Long.class), rs.getString("error_kind"),
                        List.of(json.readValue(rs.getString("bad_photos"), BadPhoto[].class))))
                .optional();
    }
}
