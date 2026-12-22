package vn.edu.fpt.campusstay.allocation;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.registration.BookingStatuses;
import vn.edu.fpt.campusstay.allocation.AllocationLoader.Cluster;
import vn.edu.fpt.campusstay.allocation.AllocationLoader.Scope;
import vn.edu.fpt.campusstay.allocation.AllocationLoader.Snapshot;
import vn.edu.fpt.campusstay.allocation.AllocationLoader.StudentInfo;
import vn.edu.fpt.campusstay.allocation.Allocator.ClusterResult;
import vn.edu.fpt.campusstay.allocation.Allocator.Placement;
import vn.edu.fpt.campusstay.allocation.Allocator.Report;
import vn.edu.fpt.campusstay.allocation.Allocator.Unplaced;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.registration.QuotaService;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Preview → commit of room allocation (spec slice 6 §5), plus manual assignment of exceptions. Lock order on commit
 * and assignment: PREVIEW batch rows → quota buckets (ascending) → application rows (ascending id) → free beds (FOR SHARE,
 * commit only, so an inventory change waits or is seen); nothing that holds an application row waits for a bucket of a
 * PAID_WAITING_ALLOCATION application, so no cycle.
 */
@Service
public class AllocationService {

    public record PreviewRequest(Long roomTypeId, Gender gender, Boolean splitOversizedGroups) {}

    public record Options(boolean splitOversizedGroups) {}

    public record RoomView(long roomId, String label, List<Long> occupantIds, List<Long> newcomerIds, Double avgScore) {}

    public record ClusterView(long roomTypeId, String roomTypeCode, String roomTypeName, Gender gender, Report report,
                              List<Placement> placements, List<Unplaced> exceptions, List<RoomView> rooms,
                              Map<Long, StudentInfo> students, Map<Long, String> bedLabels) {}

    public record Result(List<ClusterView> clusters) {}

    /** {@code result} is left out of lists. */
    public record BatchView(long id, long termId, Long roomTypeId, Gender gender, Options options, String status,
                            String createdBy, Instant createdAt, String committedBy, Instant committedAt,
                            int bookingCount, int exceptionCount, Result result) {}

    public record AssignableBed(long bedSpaceId, String label, long roomId, int occupants) {}

    /** SQL condition "bed bs is taken in term :term" (slice 6 definition), for other modules; needs :term, :now, :self. */
    public static final String BED_TAKEN = AllocationLoader.TAKEN;

    static final String STALE_MESSAGE = "Dữ liệu đã thay đổi kể từ lúc xem trước, hãy chạy lại";

    private record Batch(long id, long termId, Long roomTypeId, Gender gender, String status, String snapshotHash, String result) {}

    private record TargetApp(long id, long termId, long roomTypeId, Gender gender, String status) {}

    private final JdbcClient jdbc;
    private final AllocationLoader loader;
    private final AllocationMailer mailer;
    private final QuotaService quota;
    private final StayService stays;
    private final TransactionTemplate tx;
    private final JsonMapper json;
    private final Clock clock;

    public AllocationService(JdbcClient jdbc, AllocationLoader loader, AllocationMailer mailer, QuotaService quota,
                             StayService stays, TransactionTemplate tx, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.loader = loader;
        this.mailer = mailer;
        this.quota = quota;
        this.stays = stays;
        this.tx = tx;
        this.json = json;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- preview

    public BatchView preview(long termId, PreviewRequest r, Long userId) {
        Options options = new Options(Boolean.TRUE.equals(r.splitOversizedGroups()));
        return tx.execute(s -> {
            requireAllocatable(termId, true);
            if (r.roomTypeId() != null && !jdbc.sql("SELECT EXISTS (SELECT 1 FROM room_types WHERE id = ?)")
                    .param(r.roomTypeId()).query(Boolean.class).single()) {
                throw BusinessException.notFound();
            }
            Snapshot snap = loader.load(new Scope(termId, r.roomTypeId(), r.gender()), false);
            List<ClusterView> clusters = new ArrayList<>();
            for (Cluster c : snap.clusters()) {
                ClusterResult res = c.roomTypeActive()
                        ? Allocator.allocate(c.input(), new Allocator.Options(options.splitOversizedGroups()))
                        : inactive(c);
                clusters.add(new ClusterView(c.roomTypeId(), c.roomTypeCode(), c.roomTypeName(), c.gender(), res.report(),
                        res.placements(), res.exceptions(),
                        res.rooms().stream().map(o -> new RoomView(o.roomId(), c.roomLabels().get(o.roomId()),
                                o.occupantIds(), o.newcomerIds(), o.avgScore())).toList(),
                        c.students(), c.bedLabels()));
            }
            jdbc.sql("UPDATE allocation_batches SET status = 'DISCARDED' WHERE term_id = ? AND status = 'PREVIEW'")
                    .param(termId).update();
            long id = jdbc.sql("""
                            INSERT INTO allocation_batches (term_id, room_type_id, gender, options, status, snapshot_hash,
                                result, created_by, created_at)
                            VALUES (?, ?, ?, CAST(? AS jsonb), 'PREVIEW', ?, CAST(? AS jsonb), ?, ?) RETURNING id""")
                    .params(termId, r.roomTypeId(), r.gender() == null ? null : r.gender().name(),
                            json.writeValueAsString(options), snap.hash(), json.writeValueAsString(new Result(clusters)),
                            userId, Timestamp.from(clock.instant()))
                    .query(Long.class).single();
            return view(id, true);
        });
    }

    /** Lát 26 dòng 35: paid applications of a room type no longer in use are listed as exceptions, never placed. */
    private static ClusterResult inactive(Cluster c) {
        List<Unplaced> out = c.input().applicants().stream().map(a -> new Unplaced(a.applicationId(), a.person().studentId(),
                Allocator.ROOM_TYPE_INACTIVE, "Loại phòng " + c.roomTypeCode()
                        + " đã ngừng dùng: đổi loại phòng của đơn hoặc hủy đơn")).toList();
        return new ClusterResult(List.of(), out, List.of(), new Allocator.Report(0, out.size(), 0, 0, null, 0, 0, 0, 0));
    }

    public List<BatchView> list(long termId) {
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM academic_terms WHERE id = ?)").param(termId).query(Boolean.class).single()) {
            throw BusinessException.notFound();
        }
        return views("b.term_id = ?", termId, false);
    }

    public BatchView get(long batchId) {
        return view(batchId, true);
    }

    // ---------------------------------------------------------------- commit

    public BatchView commit(long batchId, Long userId) {
        List<Long> placed;
        try {
            placed = tx.execute(s -> {
                Batch b = lockBatch(batchId);
                requireAllocatable(b.termId(), true); // re-checked under the batch lock
                Scope scope = new Scope(b.termId(), b.roomTypeId(), b.gender());
                for (long[] bucket : loader.buckets(scope)) {
                    quota.lock(b.termId(), bucket[0], Gender.values()[(int) bucket[1]]);
                }
                if (!loader.load(scope, true).hash().equals(b.snapshotHash())) {
                    markStale(batchId); // committed with the transaction: nothing else was written
                    return null;
                }
                List<Long> apps = new ArrayList<>();
                for (ClusterView c : json.readValue(b.result(), Result.class).clusters()) {
                    for (Placement p : c.placements()) {
                        stays.startHold(jdbc.sql("""
                                        INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, status)
                                        VALUES (?, ?, ?, ?, 'ASSIGNED') RETURNING id""")
                                .params(p.applicationId(), p.studentId(), p.bedSpaceId(), b.termId()).query(Long.class).single());
                        jdbc.sql("""
                                        UPDATE room_applications SET status = 'ALLOCATED', updated_at = now()
                                        WHERE id = ? AND status = 'PAID_WAITING_ALLOCATION'""")
                                .param(p.applicationId()).update();
                        apps.add(p.applicationId());
                    }
                }
                jdbc.sql("UPDATE allocation_batches SET status = 'COMMITTED', committed_by = ?, committed_at = ? WHERE id = ?")
                        .params(userId, Timestamp.from(clock.instant()), batchId).update();
                return apps;
            });
        } catch (DataIntegrityViolationException e) {
            // Last guard: a bed got booked behind our back (spec §5). Everything rolled back.
            tx.executeWithoutResult(s -> markStale(batchId));
            throw stale();
        }
        if (placed == null) {
            throw stale();
        }
        mailer.sendResults(placed);
        return view(batchId, true);
    }

    public BatchView discard(long batchId) {
        tx.executeWithoutResult(s -> {
            lockBatch(batchId);
            jdbc.sql("UPDATE allocation_batches SET status = 'DISCARDED' WHERE id = ?").param(batchId).update();
        });
        return view(batchId, true);
    }

    // ---------------------------------------------------------------- manual assignment

    /** Assigns one waiting application to a free bed of its cluster; every preview of the term goes STALE. */
    public void assign(long applicationId, long bedSpaceId) {
        try {
            tx.executeWithoutResult(s -> {
                TargetApp app = target(applicationId, false);
                requireAllocatable(app.termId(), false); // manual assign: a deliberate pick of one free bed, allowed during renewal
                // Same order as commit: batch rows before the quota bucket (it marks them STALE below).
                jdbc.sql("SELECT id FROM allocation_batches WHERE term_id = ? AND status = 'PREVIEW' ORDER BY id FOR UPDATE")
                        .param(app.termId()).query(Long.class).list();
                quota.lock(app.termId(), app.roomTypeId(), app.gender());
                app = target(applicationId, true);
                if (!app.status().equals("PAID_WAITING_ALLOCATION")) {
                    throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Chỉ xếp tay được đơn đã thanh toán đang chờ xếp phòng");
                }
                Map<String, Object> bed = jdbc.sql("""
                                SELECT r.room_type_id, r.gender, bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND bu.active
                                    AND NOT %s AS free
                                FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                                WHERE bs.id = :bed""".formatted(AllocationLoader.TAKEN))
                        .param("bed", bedSpaceId).param("term", app.termId()).param("now", Timestamp.from(clock.instant()))
                        .param("self", applicationId).query().listOfRows().stream().findFirst()
                        .orElseThrow(BusinessException::notFound);
                if (((Number) bed.get("room_type_id")).longValue() != app.roomTypeId() || !app.gender().name().equals(bed.get("gender"))) {
                    throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "BED_WRONG_CLUSTER",
                            "Giường này thuộc loại phòng hoặc giới tính khác với đơn");
                }
                if (!Boolean.TRUE.equals(bed.get("free"))) {
                    throw bedTaken();
                }
                stays.startHold(jdbc.sql("""
                                INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, status)
                                SELECT id, student_id, ?, term_id, 'ASSIGNED' FROM room_applications WHERE id = ? RETURNING id""")
                        .params(bedSpaceId, applicationId).query(Long.class).single());
                jdbc.sql("UPDATE room_applications SET status = 'ALLOCATED', updated_at = now() WHERE id = ?").param(applicationId).update();
                jdbc.sql("UPDATE allocation_batches SET status = 'STALE' WHERE term_id = ? AND status = 'PREVIEW'")
                        .param(app.termId()).update();
            });
        } catch (DataIntegrityViolationException e) {
            throw bedTaken();
        }
        mailer.sendResults(List.of(applicationId));
    }

    /** Free beds of the application's cluster, in room order. */
    public List<AssignableBed> assignableBeds(long applicationId) {
        TargetApp app = target(applicationId, false);
        return jdbc.sql("""
                        SELECT bs.id, bu.code || '-' || r.room_number || ' / ' || bs.label AS label, r.id AS room_id,
                               (SELECT count(*) FROM bookings x JOIN bed_spaces y ON y.id = x.bed_space_id
                                WHERE y.room_id = r.id AND x.term_id = :term AND x.status IN (""" + BookingStatuses.HOLDING_BED_SQL + """
                                )) AS occupants
                        FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND bu.active AND r.room_type_id = :type
                          AND r.gender = :gender AND NOT %s
                        ORDER BY bu.code, r.floor, length(r.room_number), r.room_number, bs.label, bs.id""".formatted(AllocationLoader.TAKEN))
                .param("term", app.termId()).param("type", app.roomTypeId()).param("gender", app.gender().name())
                .param("now", Timestamp.from(clock.instant())).param("self", applicationId)
                .query((rs, i) -> new AssignableBed(rs.getLong("id"), rs.getString("label"), rs.getLong("room_id"), rs.getInt("occupants")))
                .list();
    }

    // ---------------------------------------------------------------- helpers

    private void requireAllocatable(long termId, boolean renewalClosed) {
        Map<String, Object> t = jdbc.sql("SELECT status, renewal_close_at FROM academic_terms WHERE id = ?").param(termId)
                .query().listOfRows().stream().findFirst().orElseThrow(BusinessException::notFound);
        String status = (String) t.get("status");
        if (!status.equals("OPEN") && !status.equals("ACTIVE")) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_ALLOCATABLE",
                    "Chỉ xếp phòng được cho kỳ đang mở đăng ký hoặc đang diễn ra");
        }
        // BA ruling (PR #6): batch allocation waits for the renewal window to close, so it never takes a renewer's bed.
        if (renewalClosed && t.get("renewal_close_at") instanceof Timestamp close && clock.instant().isBefore(close.toInstant())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "RENEWAL_WINDOW_OPEN",
                    "Chưa thể xếp phòng: đợt gia hạn chưa đóng (đóng lúc " + CLOSE_AT.format(close.toInstant()) + ")");
        }
    }

    private static final DateTimeFormatter CLOSE_AT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ClockConfig.ZONE);

    private Batch lockBatch(long batchId) {
        Batch b = jdbc.sql("""
                        SELECT id, term_id, room_type_id, gender, status, snapshot_hash, result::text AS result
                        FROM allocation_batches WHERE id = ? FOR UPDATE""")
                .param(batchId).query(Batch.class).optional().orElseThrow(BusinessException::notFound);
        if (!b.status().equals("PREVIEW")) {
            throw new BusinessException(HttpStatus.CONFLICT, "BATCH_NOT_PREVIEW",
                    "Bản xem trước này không còn hiệu lực (đã xác nhận, đã hủy hoặc đã cũ); hãy chạy lại");
        }
        return b;
    }

    private void markStale(long batchId) {
        jdbc.sql("UPDATE allocation_batches SET status = 'STALE' WHERE id = ? AND status = 'PREVIEW'").param(batchId).update();
    }

    private TargetApp target(long applicationId, boolean lock) {
        return jdbc.sql("SELECT id, term_id, room_type_id, gender, status FROM room_applications WHERE id = ?" + (lock ? " FOR UPDATE" : ""))
                .param(applicationId).query(TargetApp.class).optional().orElseThrow(BusinessException::notFound);
    }

    private static BusinessException stale() {
        return new BusinessException(HttpStatus.CONFLICT, "STALE_PREVIEW", STALE_MESSAGE);
    }

    private static BusinessException bedTaken() {
        return new BusinessException(HttpStatus.CONFLICT, "BED_NOT_AVAILABLE", "Giường này không còn trống");
    }

    private BatchView view(long batchId, boolean withResult) {
        return views("b.id = ?", batchId, withResult).stream().findFirst().orElseThrow(BusinessException::notFound);
    }

    private List<BatchView> views(String where, long param, boolean withResult) {
        return jdbc.sql("""
                        SELECT b.id, b.term_id, b.room_type_id, b.gender, b.options::text AS options, b.status, b.created_at,
                               b.committed_at, cu.email AS created_by, mu.email AS committed_by, b.result::text AS result
                        FROM allocation_batches b LEFT JOIN users cu ON cu.id = b.created_by LEFT JOIN users mu ON mu.id = b.committed_by
                        WHERE %s ORDER BY b.id DESC""".formatted(where))
                .param(param).query((rs, i) -> batchView(rs, withResult)).list();
    }

    private BatchView batchView(ResultSet rs, boolean withResult) throws SQLException {
        Result result = json.readValue(rs.getString("result"), Result.class);
        int bookings = result.clusters().stream().mapToInt(c -> c.placements().size()).sum();
        int exceptions = result.clusters().stream().mapToInt(c -> c.exceptions().size()).sum();
        Timestamp committed = rs.getTimestamp("committed_at");
        String gender = rs.getString("gender");
        return new BatchView(rs.getLong("id"), rs.getLong("term_id"), (Long) rs.getObject("room_type_id"),
                gender == null ? null : Gender.valueOf(gender), json.readValue(rs.getString("options"), Options.class),
                rs.getString("status"), rs.getString("created_by"), rs.getTimestamp("created_at").toInstant(),
                rs.getString("committed_by"), committed == null ? null : committed.toInstant(), bookings, exceptions,
                withResult ? result : null);
    }

}
