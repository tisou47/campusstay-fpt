package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Inspection records (spec slice 7 §3.2). Each item copies the catalog's name and current damage price, so later
 * catalog edits never change a record. Every active item must be ticked.
 */
@Service
public class InspectionService {

    public enum Condition { OK, DAMAGED, MISSING }

    public record ItemInput(@NotBlank String code, @NotNull Condition condition, @Size(max = 500) String note) {}

    public record RecordInput(@NotNull List<@Valid @NotNull ItemInput> items, List<UUID> photoIds,
                              @Size(max = 1000) String note) {}

    public record Item(String code, String name, Condition condition, String note, BigDecimal damagePrice) {}

    public record RecordView(long id, long bookingId, String kind, List<Item> items, List<String> photoIds, String note,
                             Instant createdAt) {}

    private final JdbcClient jdbc;
    private final InspectionItemService catalog;
    private final FileStorage files;
    private final JsonMapper json;
    private final Clock clock;

    public InspectionService(JdbcClient jdbc, InspectionItemService catalog, FileStorage files, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.files = files;
        this.json = json;
        this.clock = clock;
    }

    /** Checks the input against the active catalog and returns the items as they will be stored. */
    List<Item> items(RecordInput input) {
        Map<String, InspectionItemService.ItemView> active = new LinkedHashMap<>();
        catalog.active().forEach(i -> active.put(i.code(), i));
        Set<String> seen = new HashSet<>();
        for (ItemInput i : input.items()) {
            if (!active.containsKey(i.code()) || !seen.add(i.code())) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "UNKNOWN_ITEM",
                        "Mục " + i.code() + " không có trong danh mục đang dùng hoặc bị lặp", Map.of("code", i.code()));
            }
        }
        List<String> missing = active.keySet().stream().filter(c -> !seen.contains(c)).toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "MISSING_ITEMS",
                    "Biên bản còn thiếu " + missing.size() + " mục", Map.of("missing", missing));
        }
        return input.items().stream().map(i -> {
            InspectionItemService.ItemView c = active.get(i.code());
            String note = i.note() == null || i.note().isBlank() ? null : i.note().trim();
            return new Item(c.code(), c.name(), i.condition(), note, c.damagePrice());
        }).sorted((a, b) -> Integer.compare(active.get(a.code()).sortOrder(), active.get(b.code()).sortOrder())).toList();
    }

    /** Validates photos and stores the record; the caller holds the booking row lock. */
    long insert(long bookingId, String kind, List<Item> items, RecordInput input) {
        String[] photos = files.requirePhotos(input.photoIds());
        String note = input.note() == null || input.note().isBlank() ? null : input.note().trim();
        return jdbc.sql("""
                        INSERT INTO inspection_records (booking_id, kind, items, photo_paths, note, created_by, created_at)
                        VALUES (?, ?, CAST(? AS jsonb), CAST(? AS text[]), ?, ?, ?) RETURNING id""")
                .params(bookingId, kind, json.writeValueAsString(items), photos, note, CurrentUser.id(),
                        Timestamp.from(clock.instant()))
                .query(Long.class).single();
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
     *  predecessor on the same bed (a term rollover), and so on. */
    List<Item> baseline(long bookingId) {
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

    private static final String SELECT = "SELECT id, booking_id, kind, items::text AS items, photo_paths, note, created_at FROM inspection_records";

    private RecordView row(ResultSet rs, int i) throws SQLException {
        Array photos = rs.getArray("photo_paths");
        return new RecordView(rs.getLong("id"), rs.getLong("booking_id"), rs.getString("kind"),
                List.of(json.readValue(rs.getString("items"), Item[].class)),
                photos == null ? List.of() : Arrays.asList((String[]) photos.getArray()), rs.getString("note"),
                rs.getTimestamp("created_at").toInstant());
    }
}
