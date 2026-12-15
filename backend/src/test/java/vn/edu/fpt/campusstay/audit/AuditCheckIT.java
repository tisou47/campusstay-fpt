package vn.edu.fpt.campusstay.audit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.audit.AuditCheckService.CheckView;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobReport;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 15 spec 5: every way of tampering in spec 1, done with the triggers off, is found at the right row. */
class AuditCheckIT extends OperationsTestBase {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
    static final String HASH = """
            audit_log_hash(id, occurred_at, actor_id, actor_roles, action, target_type, target_id, before_state, after_state,
                reason, prev_hash)""";

    @Autowired AuditService audit;
    @Autowired AuditCheckService checks;
    @Autowired TransactionTemplate tx;
    @Autowired JobRunner runner;
    @Value("${app.upload-dir}") Path uploadDir;

    /** Ids 1–5, then 7: id 6 was used by a rolled-back transaction. */
    @BeforeEach
    void fiveRows() {
        for (int i = 1; i <= 5; i++) {
            write("TEST", Map.of("n", i), "lý do " + i);
        }
    }

    void write(String action, Object after, String reason) {
        tx.executeWithoutResult(s -> audit.record(action, AuditTarget.booking(1), Map.of("status", "CŨ"), after, reason));
    }

    void tamper(String sql, Object... params) {
        jdbc.sql("ALTER TABLE audit_log DISABLE TRIGGER USER").update();
        jdbc.sql(sql).params(params).update();
        jdbc.sql("ALTER TABLE audit_log ENABLE TRIGGER USER").update();
    }

    /** Recomputes the chain from {@code fromId} on, as someone who knows the formula would. */
    void rehashFrom(long fromId) {
        for (long id : jdbc.sql("SELECT id FROM audit_log WHERE id >= ? ORDER BY id").param(fromId).query(Long.class).list()) {
            tamper("UPDATE audit_log SET prev_hash = (SELECT hash FROM audit_log p WHERE p.id < audit_log.id ORDER BY id DESC LIMIT 1) WHERE id = ? AND id > 1", id);
            tamper("UPDATE audit_log SET hash = " + HASH + " WHERE id = ?", id);
        }
    }

    CheckView assertBroken(String kind, Long id) {
        CheckView c = checks.run(null);
        assertThat(c.passed()).as(kind).isFalse();
        assertThat(c.errorKind()).isEqualTo(kind);
        assertThat(c.brokenId()).isEqualTo(id);
        return c;
    }

    void assertPasses() {
        CheckView c = checks.run(null);
        assertThat(c.passed()).as(c.toString()).isTrue();
        assertThat(c.errorKind()).isNull();
        assertThat(c.brokenId()).isNull();
    }

    @Test
    void cleanPasses() {
        CheckView c = checks.run(null);
        assertThat(c.passed()).isTrue();
        assertThat(c.rowCount()).isEqualTo(5);
        assertThat(c.lastId()).isEqualTo(5);
        assertThat(c.lastHash()).isEqualTo(jdbc.sql("SELECT hash FROM audit_log WHERE id = 5").query(String.class).single());
        assertThat(c.badPhotos()).isEmpty();
        assertThat(checks.latest()).contains(c);
    }

    @Test
    void emptyLogPasses() {
        clearAudit();
        assertThat(checks.latest()).isEmpty();
        assertPasses();
    }

    // R5: TC-123
    @Test
    void idGapPasses() {
        jdbc.sql("SELECT nextval('audit_log_id_seq')").query(Long.class).single();
        write("TEST", null, null);
        assertThat(count("SELECT max(id) FROM audit_log")).isEqualTo(7);
        assertPasses();
    }

    @Test
    void editedRow() {
        for (String set : new String[] {"occurred_at = occurred_at + interval '1 microsecond'", "occurred_at = 'infinity'", "actor_id = 9",
                "actor_roles = 'X'", "action = 'OTHER'", "target_type = 'ROOM'", "target_id = '2'", "before_state = NULL",
                "after_state = '{\"n\": 4}'", "reason = NULL"}) {
            clearAudit();
            fiveRows();
            tamper("UPDATE audit_log SET " + set + " WHERE id = 3");
            assertBroken("CONTENT", 3L);
        }
    }

    /** Dropping NOT NULL and blanking a column must not hide the row, nor crash the check before it saves the failure. */
    @Test
    void blankedColumns() throws Exception {
        photo();
        for (String column : new String[] {"hash", "prev_hash", "target_id"}) {
            tx.executeWithoutResult(s -> {
                s.setRollbackOnly();
                jdbc.sql("ALTER TABLE audit_log DISABLE TRIGGER USER, ALTER COLUMN " + column + " DROP NOT NULL").update();
                jdbc.sql("UPDATE audit_log SET reason = 'sửa lén', " + column + " = NULL WHERE id = 6").update();
                assertBroken("CONTENT", 6L);
            });
        }
        assertPasses();
    }

    @Test
    void editedRowWithItsOwnHashRedone() {
        tamper("UPDATE audit_log SET reason = 'sửa lén' WHERE id = 3");
        tamper("UPDATE audit_log SET hash = " + HASH + " WHERE id = 3");
        assertBroken("LINK", 4L);
    }

    // R5: TC-122
    @Test
    void deletedMiddleRow() {
        tamper("DELETE FROM audit_log WHERE id = 3");
        assertBroken("LINK", 4L);
    }

    @Test
    void deletedFirstRow() {
        tamper("DELETE FROM audit_log WHERE id = 1");
        assertBroken("LINK", 2L);
    }

    @Test
    void insertedRow() {
        jdbc.sql("SELECT nextval('audit_log_id_seq')").query(Long.class).single();
        write("TEST", null, null); // 7, so 6 is free
        tamper("""
                INSERT INTO audit_log (id, action, target_type, target_id, prev_hash, hash)
                SELECT 6, 'FAKE', 'BOOKING', '1', hash, repeat('a', 64) FROM audit_log WHERE id = 5""");
        assertBroken("CONTENT", 6L);
        tamper("UPDATE audit_log SET hash = " + HASH + " WHERE id = 6");
        assertBroken("LINK", 7L);
    }

    @Test
    void deletedTail() {
        assertPasses();
        tamper("DELETE FROM audit_log WHERE id >= 4");
        assertBroken("TAIL", 5L);
        write("TEST", null, null);
        assertBroken("TAIL", 5L);
    }

    @Test
    void rewrittenChain() {
        assertPasses();
        tamper("UPDATE audit_log SET reason = 'sửa lén' WHERE id = 3");
        rehashFrom(3);
        assertBroken("TAIL", 5L);
    }

    @Test
    void failureStaysUntilRestored() {
        assertPasses();
        tamper("UPDATE audit_log SET reason = 'sửa lén' WHERE id = 3");
        assertBroken("CONTENT", 3L);
        assertBroken("CONTENT", 3L);
        tamper("UPDATE audit_log SET reason = 'lý do 3' WHERE id = 3");
        assertPasses();
    }

    String photo() throws Exception {
        return read(mvc.perform(multipart(API + "/admin/files").file(new MockMultipartFile("file", "a.jpg", "image/jpeg", JPEG))
                .header("Authorization", staff)).andExpect(status().isCreated()), "$.id");
    }

    void assertBadPhoto(String id, String problem) {
        CheckView c = assertBroken("PHOTO", null);
        long row = jdbc.sql("SELECT id FROM audit_log WHERE action = 'PHOTO_STORE' AND target_id = ?").param(id).query(Long.class).single();
        assertThat(c.badPhotos()).containsExactly(new AuditCheckService.BadPhoto(id, row, problem));
        assertThat(c.photoCount()).isEqualTo(2);
    }

    // R5: TC-124
    @Test
    void photoByteChanged_evenWithUploadedFilesChangedToo() throws Exception {
        photo();
        String id = photo();
        assertPasses();
        byte[] other = JPEG.clone();
        other[9] = 'X';
        Files.write(uploadDir.resolve(id), other);
        assertBadPhoto(id, "CHANGED");
        jdbc.sql("UPDATE uploaded_files SET sha256 = ? WHERE id::text = ?")
                .params(vn.edu.fpt.campusstay.operations.FileStorage.sha256(other), id).update();
        assertBadPhoto(id, "CHANGED");
        Files.write(uploadDir.resolve(id), JPEG);
        assertPasses();
    }

    @Test
    void photoDeleted() throws Exception {
        photo();
        String id = photo();
        Files.delete(uploadDir.resolve(id));
        assertBadPhoto(id, "MISSING");
    }

    /** A photo lost for good fails every later check; the tail must stay protected all the same. */
    @Test
    void tailStillWatchedWhenAPhotoIsLost() throws Exception {
        photo();
        String id = photo();
        Files.delete(uploadDir.resolve(id));
        write("TEST", null, null);
        assertBadPhoto(id, "MISSING");
        tamper("DELETE FROM audit_log WHERE id = 8");
        assertBroken("TAIL", 8L);
        assertBroken("TAIL", 8L);
    }

    /** A tampered row must never make the check read outside the photo folder, nor crash it. */
    @Test
    void photoTargetNotUuid() throws Exception {
        photo();
        tamper("UPDATE audit_log SET target_id = '../x' WHERE action = 'PHOTO_STORE'");
        CheckView c = assertBroken("CONTENT", 6L);
        assertThat(c.badPhotos()).containsExactly(new AuditCheckService.BadPhoto("../x", 6, "MISSING"));
    }

    @Test
    void oldPhotosCountedNotFailed() {
        jdbc.sql("""
                INSERT INTO uploaded_files (id, content_type, size_bytes, created_at)
                VALUES (gen_random_uuid(), 'image/jpeg', 1, now())""").update();
        CheckView c = checks.run(null);
        assertThat(c.passed()).isTrue();
        assertThat(c.oldPhotoCount()).isEqualTo(1);
        assertThat(c.photoCount()).isZero();
    }

    @Test
    void otherTimeZonePasses() {
        tx.executeWithoutResult(s -> {
            jdbc.sql("SET LOCAL TIME ZONE 'America/New_York'").update();
            assertPasses();
        });
    }

    @Test
    void oddContentPasses() {
        write("TEST", Map.of("a", new java.math.BigDecimal("1.0"), "b", List.of(Map.of("x", "\"'\\")), "c", "🏠 Điều hòa\n"),
                "Lý do 'có' \"nháy\" \\ 🏠");
        assertPasses();
    }

    @Test
    void checkWhileWriting() throws Exception {
        try (var pool = Executors.newFixedThreadPool(5)) {
            List<Future<?>> writers = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                writers.add(pool.submit(() -> {
                    for (int n = 0; n < 40; n++) {
                        write("TEST", Map.of("n", n), null);
                    }
                }));
            }
            for (int i = 0; i < 20; i++) {
                assertPasses();
            }
            for (Future<?> w : writers) {
                w.get(30, TimeUnit.SECONDS);
            }
        }
        assertPasses();
    }

    @Test
    void jobRunsOncePerCatchUp() {
        runner.tick(clock.instant(), true);
        assertThat(count("SELECT count(*) FROM audit_checks")).isEqualTo(1);
        clock.set(NOW.plus(Duration.ofDays(5)));
        runner.tick(clock.instant(), true);
        assertThat(count("SELECT count(*) FROM audit_checks")).isEqualTo(2);
        assertThat(jdbc.sql("SELECT last_run_date::text FROM job_runs WHERE job_name = 'AUDIT_CHECK'").query(String.class).single())
                .isEqualTo("2026-12-14");
        runner.tick(clock.instant(), true);
        assertThat(count("SELECT count(*) FROM audit_checks")).isEqualTo(2);
    }

    @Test
    void jobReportsFailureButCompletes() {
        tamper("UPDATE audit_log SET reason = 'sửa lén' WHERE id = 3");
        JobReport report = runner.tick(clock.instant(), true);
        assertThat(report.items()).filteredOn(i -> i.job().equals("AUDIT_CHECK")).singleElement()
                .extracting(JobReport.Item::summary).asString().contains("không đạt").contains("dòng 3");
        assertThat(count("SELECT count(*) FROM job_runs WHERE job_name = 'AUDIT_CHECK'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_checks WHERE NOT passed AND checked_by IS NULL")).isEqualTo(1);
    }

    /** BA 8.2 A: a broken log only warns. */
    @Test
    void businessRunsWhenBroken() throws Exception {
        long b = booking(student("SE180001", Gender.MALE), bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        tamper("UPDATE audit_log SET reason = 'sửa lén' WHERE id = 3");
        assertBroken("CONTENT", 3L);
        checkOutAndSettle(b, "{\"leaveReason\":\"VOLUNTARY\",\"items\":" + allOk() + ",\"photoIds\":[]}").andExpect(status().isOk());
        assertThat(bookingStatus(b)).isEqualTo("CHECKED_OUT");
        assertBroken("CONTENT", 3L);
    }
}
