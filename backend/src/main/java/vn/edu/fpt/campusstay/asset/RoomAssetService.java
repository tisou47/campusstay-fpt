package vn.edu.fpt.campusstay.asset;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.asset.AssetViews.AssetEvent;
import vn.edu.fpt.campusstay.asset.AssetViews.AssetView;
import vn.edu.fpt.campusstay.asset.AssetViews.RecordItem;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.InspectionService.Condition;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The register of what each room holds (spec 2026-12-22-tai-san-phong §4.2). Owns the three tables of V32. */
@Service
public class RoomAssetService {

    private static final String CODE = "'TS-' || lpad(a.id::text, greatest(6, length(a.id::text)), '0')";

    /** Rows the room still has, of items the catalog still shows. */
    private static final String FROM = """
             FROM room_assets a JOIN inspection_items i ON i.id = a.item_id JOIN rooms r ON r.id = a.room_id
            JOIN buildings bu ON bu.id = r.building_id LEFT JOIN bed_spaces bs ON bs.id = a.bed_space_id
            """;
    private static final String LIVE = " WHERE a.removed_at IS NULL AND i.active";
    private static final String SELECT = "SELECT a.id, " + CODE + """
             AS code, a.room_id, bu.code || '-' || r.room_number AS room_label, bs.label AS bed_label, i.id AS item_id,
            i.code AS item_code, i.name AS item_name, i.category, i.scope, a.condition, m.id AS open_request_id,
            'SC-' || lpad(m.id::text, greatest(6, length(m.id::text)), '0') AS open_request_code, a.created_at""" + FROM + """
            LEFT JOIN LATERAL (SELECT id FROM maintenance_requests WHERE asset_id = a.id AND status IN ('OPEN', 'IN_PROGRESS')
                ORDER BY id DESC LIMIT 1) m ON TRUE
            """;
    private static final String IN_ROOM_ORDER = " ORDER BY a.bed_space_id NULLS LAST, i.sort_order, a.id";

    private record Row(long id, long roomId, String condition, boolean removed, String code, String itemName, String bedLabel) {}

    private final JdbcClient jdbc;
    private final AuditService audit;
    private final Clock clock;

    public RoomAssetService(JdbcClient jdbc, AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- what a room type should have

    /** A new type starts with the whole catalog; the manager takes out what it lacks. */
    public void startType(long typeId, boolean airConditioner) {
        jdbc.sql("""
                        INSERT INTO room_type_items (room_type_id, item_id)
                        SELECT ?, id FROM inspection_items WHERE active AND (code <> 'AIR_CON' OR ?)""")
                .params(typeId, airConditioner).update();
    }

    @Transactional(readOnly = true)
    public List<Long> typeItems(long typeId) {
        return jdbc.sql("""
                        SELECT i.id FROM room_type_items t JOIN inspection_items i ON i.id = t.item_id
                        WHERE t.room_type_id = ? ORDER BY i.sort_order, i.id""")
                .param(typeId).query(Long.class).list();
    }

    /** Rooms keep what they have; {@link #applyType} adds what is new. */
    @Transactional
    public void setTypeItems(long typeId, List<Long> itemIds) {
        lockType(typeId);
        List<String> before = typeItemCodes(typeId);
        jdbc.sql("DELETE FROM room_type_items WHERE room_type_id = ?").param(typeId).update();
        Long[] ids = new HashSet<>(itemIds).toArray(Long[]::new);
        int written = jdbc.sql("INSERT INTO room_type_items (room_type_id, item_id) SELECT ?, id FROM inspection_items WHERE id = ANY (?)")
                .params(typeId, ids).update();
        if (written != ids.length) {
            throw BusinessException.notFound();
        }
        audit.record("ROOM_TYPE_ITEMS_UPDATE", AuditTarget.roomType(typeId), Map.of("items", before),
                Map.of("items", typeItemCodes(typeId)), null);
    }

    /** Gives every room of the type what it lacks and takes nothing away; how many things were added. */
    @Transactional
    public int applyType(long typeId) {
        lockType(typeId);
        int added = fill(jdbc.sql("SELECT id FROM rooms WHERE room_type_id = ?").param(typeId).query(Long.class).list(),
                "Bổ sung theo loại phòng");
        if (added > 0) {
            audit.record("ROOM_ASSET_ADD", AuditTarget.roomType(typeId), null, Map.of("added", added), null);
        }
        return added;
    }

    /** The rooms and beds must already be flushed: JPA writes them, this reads them with SQL. */
    @Transactional
    public int fill(Collection<Long> roomIds, String note) {
        return jdbc.sql("""
                        WITH added AS (
                            INSERT INTO room_assets (room_id, bed_space_id, item_id, created_at)
                            SELECT r.id, bs.id, i.id, :at
                            FROM rooms r JOIN room_type_items t ON t.room_type_id = r.room_type_id
                            JOIN inspection_items i ON i.id = t.item_id AND i.active
                            LEFT JOIN bed_spaces bs ON bs.room_id = r.id AND i.scope = 'PERSONAL'
                            WHERE r.id = ANY (:rooms) AND (i.scope = 'SHARED' OR bs.id IS NOT NULL)
                            ORDER BY r.id, bs.id NULLS LAST, i.sort_order
                            ON CONFLICT DO NOTHING RETURNING id)
                        INSERT INTO room_asset_events (asset_id, at, actor_id, kind, to_condition, source, note)
                        SELECT id, :at, :actor, 'ADDED', 'OK', 'MANUAL', :note FROM added""")
                .param("at", now()).param("rooms", roomIds.toArray(Long[]::new)).param("actor", CurrentUser.id(), java.sql.Types.BIGINT)
                .param("note", note).update();
    }

    // ---------------------------------------------------------------- reading

    @Transactional(readOnly = true)
    public PageResult<AssetView> search(Long buildingId, Long itemId, Condition condition, int page, int size) {
        String where = LIVE + (buildingId == null ? "" : " AND r.building_id = :building")
                + (itemId == null ? "" : " AND a.item_id = :item") + (condition == null ? "" : " AND a.condition = :condition");
        Map<String, Object> params = new HashMap<>();
        params.put("building", buildingId);
        params.put("item", itemId);
        params.put("condition", condition == null ? null : condition.name());
        params.values().removeIf(Objects::isNull);
        long total = jdbc.sql("SELECT count(*)" + FROM + where).params(params).query(Long.class).single();
        List<AssetView> items = jdbc.sql(SELECT + where + "\n" + """
                        ORDER BY bu.code, r.floor, length(r.room_number), r.room_number, a.bed_space_id NULLS LAST, i.sort_order, a.id
                        LIMIT :size OFFSET :offset""")
                .params(params).param("size", size).param("offset", (long) page * size).query(AssetView.class).list();
        return new PageResult<>(items, total, page, size);
    }

    @Transactional(readOnly = true)
    public List<AssetView> ofRoom(long roomId) {
        requireRoom(roomId);
        return jdbc.sql(SELECT + LIVE + " AND a.room_id = ?" + IN_ROOM_ORDER).param(roomId).query(AssetView.class).list();
    }

    /** {@link #ofRoom}, every row locked in the order all writers use, so nothing changes until the caller commits. */
    public List<AssetView> lockRoom(long roomId) {
        jdbc.sql("SELECT id FROM room_assets WHERE room_id = ? AND removed_at IS NULL ORDER BY id FOR UPDATE").param(roomId)
                .query(Long.class).list();
        return ofRoom(roomId);
    }

    /** What the person in this bed answers for: the bed's own things, then the room's. */
    public List<AssetView> ofBed(long bedSpaceId) {
        return jdbc.sql(SELECT + LIVE + "\n" + """
                        AND (a.bed_space_id = :bed OR (a.bed_space_id IS NULL
                            AND a.room_id = (SELECT room_id FROM bed_spaces WHERE id = :bed)))""" + IN_ROOM_ORDER)
                .param("bed", bedSpaceId).query(AssetView.class).list();
    }

    /** Every line of an inspection record for this bed, in the catalog's order. */
    public List<RecordItem> recordItems(long bedSpaceId) {
        return jdbc.sql("""
                        SELECT a.id AS asset_id, i.code, i.name, i.category, i.scope, i.damage_price, a.condition
                        FROM room_assets a JOIN inspection_items i ON i.id = a.item_id
                        WHERE a.removed_at IS NULL AND i.active AND (a.bed_space_id = :bed OR (a.bed_space_id IS NULL
                            AND a.room_id = (SELECT room_id FROM bed_spaces WHERE id = :bed)))
                        ORDER BY i.sort_order, i.id""").param("bed", bedSpaceId).query(RecordItem.class).list();
    }

    @Transactional(readOnly = true)
    public List<AssetEvent> events(long id) {
        List<AssetEvent> events = jdbc.sql("""
                        SELECT e.at, COALESCE(s.full_name, u.email, 'Hệ thống') AS actor_label, e.kind, e.from_condition,
                               e.to_condition, e.source, e.source_id, e.note
                        FROM room_asset_events e LEFT JOIN users u ON u.id = e.actor_id LEFT JOIN students s ON s.id = u.student_id
                        WHERE e.asset_id = ? ORDER BY e.id""").param(id).query(AssetEvent.class).list();
        if (events.isEmpty()) { // every asset has at least its ADDED row
            throw BusinessException.notFound();
        }
        return events;
    }

    // ---------------------------------------------------------------- by hand

    @Transactional
    public AssetView add(long roomId, long itemId, Long bedSpaceId) {
        requireRoom(roomId);
        // KEY SHARE: the item cannot turn personal or shared under us (InspectionItemService locks it for its edit).
        String scope = jdbc.sql("SELECT scope FROM inspection_items WHERE id = ? AND active FOR KEY SHARE").param(itemId)
                .query(String.class).optional().orElseThrow(BusinessException::notFound);
        boolean fits = bedSpaceId == null ? scope.equals("SHARED") : scope.equals("PERSONAL")
                && jdbc.sql("SELECT EXISTS (SELECT 1 FROM bed_spaces WHERE id = ? AND room_id = ?)").params(bedSpaceId, roomId)
                        .query(Boolean.class).single();
        if (!fits) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_POSITION",
                    "Đồ riêng phải chọn giường của phòng, đồ chung thì không");
        }
        long id;
        try {
            id = jdbc.sql("INSERT INTO room_assets (room_id, bed_space_id, item_id, created_at) VALUES (?, ?, ?, ?) RETURNING id")
                    .params(roomId, bedSpaceId, itemId, now()).query(Long.class).single();
        } catch (DuplicateKeyException e) {
            throw new BusinessException(HttpStatus.CONFLICT, "ASSET_EXISTS", "Vị trí này đã có món đó");
        }
        event(id, "ADDED", null, "OK", "MANUAL", null, null);
        audit.record("ROOM_ASSET_ADD", AuditTarget.room(roomId), null, values(lock(id)), null);
        return get(id);
    }

    @Transactional
    public AssetView setCondition(long id, Condition to, String reason) {
        String why = reason(reason);
        Row before = lockLive(id);
        if (change(id, to, "MANUAL", null, why)) {
            audit.record("ROOM_ASSET_CONDITION", AuditTarget.room(before.roomId()), values(before), values(lock(id)), why);
        }
        return get(id);
    }

    @Transactional
    public void remove(long id, String reason) {
        String why = reason(reason);
        Row before = lockLive(id);
        jdbc.sql("UPDATE room_assets SET removed_at = ? WHERE id = ?").params(now(), id).update();
        event(id, "REMOVED", before.condition(), null, "MANUAL", null, why);
        audit.record("ROOM_ASSET_REMOVE", AuditTarget.room(before.roomId()), values(before), null, why);
    }

    // ---------------------------------------------------------------- the only way a condition changes

    /** False, with nothing written, when it already is so or the thing has left the room. */
    @Transactional
    public boolean change(long id, Condition to, String source, Long sourceId, String note) {
        Row row = lock(id);
        if (row.removed() || row.condition().equals(to.name())) {
            return false;
        }
        jdbc.sql("UPDATE room_assets SET condition = ? WHERE id = ?").params(to.name(), id).update();
        event(id, "CONDITION", row.condition(), to.name(), source, sourceId, note);
        return true;
    }

    /**
     * A record tells the register what it found (spec §4.2 rule 6). A student checking in can only report something worse:
     * their "OK" never clears what staff marked. The caller holds the booking lock.
     */
    public void applyRecord(long bedSpaceId, List<InspectionService.Item> items, boolean byStaff, Long recordId) {
        Map<String, InspectionService.Item> found = new HashMap<>();
        items.forEach(i -> found.put(i.code(), i));
        recordItems(bedSpaceId).stream().sorted(Comparator.comparingLong(RecordItem::assetId)).forEach(a -> {
            InspectionService.Item i = found.get(a.code());
            if (i != null && i.condition() != a.condition() && (byStaff || i.condition() != Condition.OK)) {
                change(a.assetId(), i.condition(), "INSPECTION", recordId, i.note());
            }
        });
    }

    // ---------------------------------------------------------------- helpers

    private void event(long id, String kind, String from, String to, String source, Long sourceId, String note) {
        jdbc.sql("""
                        INSERT INTO room_asset_events (asset_id, at, actor_id, kind, from_condition, to_condition, source, source_id, note)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(id, now(), CurrentUser.id(), kind, from, to, source, sourceId, note).update();
    }

    private Row lock(long id) {
        return jdbc.sql("SELECT a.id, a.room_id, a.condition, a.removed_at IS NOT NULL AS removed, " + CODE + """
                         AS code, i.name AS item_name, bs.label AS bed_label
                        FROM room_assets a JOIN inspection_items i ON i.id = a.item_id LEFT JOIN bed_spaces bs ON bs.id = a.bed_space_id
                        WHERE a.id = ? FOR UPDATE OF a""").param(id).query(Row.class).optional().orElseThrow(BusinessException::notFound);
    }

    private Row lockLive(long id) {
        Row row = lock(id);
        if (row.removed()) {
            throw new BusinessException(HttpStatus.CONFLICT, "ASSET_REMOVED", "Món này đã bỏ khỏi phòng, hãy tải lại");
        }
        return row;
    }

    private AssetView get(long id) {
        return jdbc.sql(SELECT + " WHERE a.id = ?").param(id).query(AssetView.class).single();
    }

    private static Map<String, Object> values(Row r) {
        return Map.of("asset", r.code(), "item", r.itemName(), "bed", r.bedLabel() == null ? "Chung" : r.bedLabel(),
                "condition", r.condition());
    }

    private List<String> typeItemCodes(long typeId) {
        return jdbc.sql("""
                        SELECT i.code FROM room_type_items t JOIN inspection_items i ON i.id = t.item_id
                        WHERE t.room_type_id = ? ORDER BY i.sort_order, i.id""")
                .param(typeId).query(String.class).list();
    }

    private void lockType(long typeId) {
        jdbc.sql("SELECT id FROM room_types WHERE id = ? FOR NO KEY UPDATE").param(typeId).query(Long.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    private void requireRoom(long roomId) {
        jdbc.sql("SELECT id FROM rooms WHERE id = ?").param(roomId).query(Long.class).optional().orElseThrow(BusinessException::notFound);
    }

    private static String reason(String value) {
        String s = value.strip();
        if (s.length() < 5 || s.length() > 500) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Lý do phải dài 5–500 ký tự");
        }
        return s;
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
