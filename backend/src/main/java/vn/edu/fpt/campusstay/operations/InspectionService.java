package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.asset.AssetViews.RecordItem;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.MaxChars;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Inspection records (spec slice 7 §3.2). Each item copies the catalog's name and current damage price, so later
 * catalog edits never change a record. Every active item must be ticked.
 */
@Service
public class InspectionService {

    public enum Condition { OK, DAMAGED, MISSING }

    public record ItemInput(@NotBlank String code, @NotNull Condition condition, @MaxChars(500) String note) {}

    public record RecordInput(@NotNull List<@Valid @NotNull ItemInput> items, List<UUID> photoIds,
                              @Size(max = 1000) String note) {}

    public record Item(String code, String name, Condition condition, String note, BigDecimal damagePrice) {}

    public record RecordView(long id, long bookingId, String kind, List<Item> items, List<String> photoIds, String note,
                             Instant createdAt, String submittedByRole, boolean autoAccepted,
                             Map<String, List<String>> itemPhotos) {}

    /** Slice 13 spec 5.2: one item of a record the student makes in the app, with its photos. */
    public record StudentItemInput(@NotBlank String code, @NotNull Condition condition, @MaxChars(500) String note,
                                   List<UUID> photoIds) {}

    public record StudentRecordInput(@NotNull List<@Valid @NotNull StudentItemInput> items, List<UUID> overviewPhotoIds,
                                     @Size(max = 1000) String note) {}

    private final JdbcClient jdbc;
    private final RoomAssetService assets;
    private final FileStorage files;
    private final JsonMapper json;
    private final Clock clock;
    private final SettingsService settings;
    private final AuditService audit;

    public InspectionService(JdbcClient jdbc, RoomAssetService assets, FileStorage files, JsonMapper json, Clock clock,
                             SettingsService settings, AuditService audit) {
        this.settings = settings;
        this.audit = audit;
        this.jdbc = jdbc;
        this.assets = assets;
        this.files = files;
        this.json = json;
        this.clock = clock;
    }

    /** Checks the input against what the bed and its room hold and returns the items as they will be stored. */
    public List<Item> items(long bedSpaceId, RecordInput input) {
        Map<String, RecordItem> held = new LinkedHashMap<>();
        assets.recordItems(bedSpaceId).forEach(i -> held.put(i.code(), i));
        Set<String> seen = new HashSet<>();
        for (ItemInput i : input.items()) {
            if (!held.containsKey(i.code()) || !seen.add(i.code())) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "UNKNOWN_ITEM",
                        "Mục " + i.code() + " không có trong sổ tài sản của phòng hoặc bị lặp", Map.of("code", i.code()));
            }
        }
        List<String> missing = held.keySet().stream().filter(c -> !seen.contains(c)).toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "MISSING_ITEMS",
                    "Biên bản còn thiếu " + missing.size() + " mục", Map.of("missing", missing));
        }
        Map<String, ItemInput> given = input.items().stream().collect(Collectors.toMap(ItemInput::code, Function.identity()));
        return held.values().stream().map(c -> {
            ItemInput i = given.get(c.code());
            String note = i.note() == null || i.note().isBlank() ? null : i.note().trim();
            return new Item(c.code(), c.name(), i.condition(), note, c.damagePrice());
        }).toList();
    }

    /** A record made by staff: validates photos, stores it and updates the register; the caller holds the booking row lock. */
    public long insert(long bookingId, String kind, List<Item> items, RecordInput input) {
        long id = insert(bookingId, kind, items, files.requirePhotos(input.photoIds()), input.note(), "STAFF", false, Map.of());
        assets.applyRecord(bedOf(bookingId), items, true, id);
        return id;
    }

    private long bedOf(long bookingId) {
        return jdbc.sql("SELECT bed_space_id FROM bookings WHERE id = ?").param(bookingId).query(Long.class).single();
    }

    private long insert(long bookingId, String kind, List<Item> items, String[] photos, String note, String submittedByRole,
                        boolean autoAccepted, Map<String, List<String>> itemPhotos) {
        return jdbc.sql("""
                        INSERT INTO inspection_records (booking_id, kind, items, photo_paths, note, created_by, created_at,
                            submitted_by_role, auto_accepted, item_photos)
                        VALUES (?, ?, CAST(? AS jsonb), CAST(? AS text[]), ?, ?, ?, ?, ?, CAST(? AS jsonb)) RETURNING id""")
                .params(bookingId, kind, json.writeValueAsString(items), photos,
                        note == null || note.isBlank() ? null : note.trim(), CurrentUser.id(), Timestamp.from(clock.instant()),
                        submittedByRole, autoAccepted, json.writeValueAsString(itemPhotos))
                .query(Long.class).single();
    }

    /**
     * Slice 13 spec 5.2: a record the student makes in the app. Every item of the bed and room; a damaged or missing one needs a note
     * and a photo; enough overview photos; every photo taken with a capture token of this booking and kind (plan ruling
     * 6: {@code photo_paths} holds them all, {@code item_photos} only says which item each belongs to). One per kind.
     * The caller holds the booking row lock.
     */
    public long insertStudentRecord(long bookingId, String kind, StudentRecordInput in) {
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM inspection_records WHERE booking_id = ? AND kind = ?)")
                .params(bookingId, kind).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.CONFLICT, "RECORD_ALREADY_SUBMITTED", "Biên bản này đã được nộp, không sửa được");
        }
        long bed = bedOf(bookingId);
        List<Item> items = items(bed, new RecordInput(in.items().stream()
                .map(i -> new ItemInput(i.code(), i.condition(), i.note())).toList(), null, in.note()));
        Map<String, List<String>> itemPhotos = new LinkedHashMap<>();
        List<UUID> all = new ArrayList<>(in.overviewPhotoIds() == null ? List.of() : in.overviewPhotoIds());
        for (StudentItemInput i : in.items()) {
            List<UUID> photos = i.photoIds() == null ? List.of() : i.photoIds();
            if (i.condition() != Condition.OK) {
                if (i.note() == null || i.note().isBlank()) {
                    throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOTE_REQUIRED",
                            "Mục hỏng hoặc mất phải có ghi chú", Map.of("code", i.code()));
                }
                if (photos.isEmpty()) {
                    throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PHOTO_REQUIRED",
                            "Mục hỏng hoặc mất phải có ít nhất một ảnh", Map.of("code", i.code()));
                }
            }
            if (!photos.isEmpty()) {
                itemPhotos.put(i.code(), photos.stream().map(UUID::toString).toList());
                all.addAll(photos);
            }
        }
        int min = settings.getInt(SettingKey.MIN_OVERVIEW_PHOTOS);
        if ((in.overviewPhotoIds() == null ? 0 : in.overviewPhotoIds().size()) < min) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_ENOUGH_OVERVIEW_PHOTOS",
                    "Cần ít nhất " + min + " ảnh toàn cảnh phòng", Map.of("min", min));
        }
        if (kind.equals("CHECK_IN")) {
            items = brokenBefore(bed, items);
        }
        String[] photos = files.requireCapturedPhotos(all, bookingId, kind);
        long id = insert(bookingId, kind, items, photos, in.note(), "STUDENT", false, itemPhotos);
        if (kind.equals("CHECK_IN")) { // a check-out waits for staff to confirm it (CheckoutReviewService.confirm)
            assets.applyRecord(bed, items, false, id);
        }
        audit.record("INSPECTION_SUBMIT", AuditTarget.inspection(id), null,
                Map.of("bookingId", bookingId, "kind", kind, "role", "STUDENT", "photos", photos.length), null);
        return id;
    }

    /** "Tốt" on a thing the register says was broken before they came would bill them for it later: the register wins. */
    private List<Item> brokenBefore(long bedSpaceId, List<Item> items) {
        Map<String, Condition> register = assets.recordItems(bedSpaceId).stream()
                .collect(Collectors.toMap(RecordItem::code, RecordItem::condition));
        return items.stream().map(i -> i.condition() == Condition.OK && register.getOrDefault(i.code(), Condition.OK) != Condition.OK
                ? new Item(i.code(), i.name(), register.get(i.code()), "Sinh viên chọn Tốt; sổ tài sản đã ghi "
                        + (register.get(i.code()) == Condition.MISSING ? "mất" : "hỏng") + " từ trước", i.damagePrice())
                : i).toList();
    }

    /**
     * A self check-in whose record is still due, about to leave: close it as the job would (spec 5.3), else the
     * check-out has no baseline and damage reads 0. The caller holds the booking row lock.
     */
    public void closeDueCheckIn(long bookingId) {
        if (checkInDue(bookingId)) {
            autoAcceptCheckIn(bookingId, settings.getInt(SettingKey.CHECKIN_REPORT_HOURS));
        }
    }

    private boolean checkInDue(long bookingId) {
        return jdbc.sql("""
                        SELECT checkin_report_due_at IS NOT NULL AND NOT EXISTS (SELECT 1 FROM inspection_records r
                            WHERE r.booking_id = b.id AND r.kind = 'CHECK_IN') FROM bookings b WHERE id = ?""")
                .param(bookingId).query(Boolean.class).single();
    }

    private List<Item> fromRegister(long bookingId) {
        return assets.recordItems(bedOf(bookingId)).stream()
                .map(c -> new Item(c.code(), c.name(), c.condition(), null, c.damagePrice())).toList();
    }

    /** Slice 13 spec 5.3: the student did not send their check-in record in time; it says what the register says (BR-NP-04). */
    public long autoAcceptCheckIn(long bookingId, int hours) {
        long id = insert(bookingId, "CHECK_IN", fromRegister(bookingId), new String[0], "Tự chốt sau " + hours + " giờ", "AUTO", true, Map.of());
        audit.record("INSPECTION_AUTO", AuditTarget.inspection(id), null, Map.of("bookingId", bookingId), null);
        return id;
    }

    public List<RecordView> forBooking(long bookingId) {
        return jdbc.sql(SELECT + " WHERE booking_id = ? ORDER BY id").param(bookingId).query(this::row).list();
    }

    /** Records of every booking of the student, newest first. */
    public List<RecordView> forStudent(long studentId) {
        return jdbc.sql(SELECT + " WHERE booking_id IN (SELECT id FROM bookings WHERE student_id = ?) ORDER BY id DESC")
                .param(studentId).query(this::row).list();
    }

    /** The baseline a check-out is compared with (plan ruling 4): this booking's CHECK_IN record, else that of the
     *  predecessor on the same bed (a term rollover), and so on; a record still due counts as {@link #closeDueCheckIn}
     *  would write it, so a preview reads the same damage. */
    public List<Item> baseline(long bookingId) {
        if (checkInDue(bookingId)) {
            return fromRegister(bookingId);
        }
        return jdbc.sql("""
                        WITH RECURSIVE chain AS (
                            SELECT id, previous_booking_id, bed_space_id, 0 AS depth FROM bookings WHERE id = ?
                            UNION ALL
                            SELECT p.id, p.previous_booking_id, p.bed_space_id, c.depth + 1
                            FROM bookings p JOIN chain c ON p.id = c.previous_booking_id AND p.bed_space_id = c.bed_space_id)
                        SELECT r.items::text FROM inspection_records r JOIN chain c ON c.id = r.booking_id
                        WHERE r.kind = 'CHECK_IN' ORDER BY c.depth LIMIT 1""")
                .param(bookingId).query(String.class).optional()
                .map(s -> List.of(json.readValue(s, Item[].class))).orElse(List.of());
    }

    private static final String SELECT = """
            SELECT id, booking_id, kind, items::text AS items, photo_paths, note, created_at, submitted_by_role, auto_accepted,
                   item_photos::text AS item_photos FROM inspection_records""";

    @SuppressWarnings("unchecked")
    private RecordView row(ResultSet rs, int i) throws SQLException {
        Array photos = rs.getArray("photo_paths");
        return new RecordView(rs.getLong("id"), rs.getLong("booking_id"), rs.getString("kind"),
                List.of(json.readValue(rs.getString("items"), Item[].class)),
                photos == null ? List.of() : Arrays.asList((String[]) photos.getArray()), rs.getString("note"),
                rs.getTimestamp("created_at").toInstant(), rs.getString("submitted_by_role"), rs.getBoolean("auto_accepted"),
                json.readValue(rs.getString("item_photos"), Map.class));
    }
}
