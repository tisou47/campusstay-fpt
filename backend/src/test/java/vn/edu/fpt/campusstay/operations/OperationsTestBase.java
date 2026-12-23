package vn.edu.fpt.campusstay.operations;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.MutableClock;
import vn.edu.fpt.campusstay.auth.JwtService;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Empty inventory/registration/operations tables, clock pinned at {@link #NOW} (2026-12-09, Vietnam), building DOM_A,
 * FALL_2026 ACTIVE (2026-09-07..2026-12-31), SPRING_2027 OPEN (2027-01-04..2027-04-30), room types R4 (price
 * 3,000,000 in both terms) and R2 (4,200,000), the seeded inspection catalog, settings at their defaults.
 */
public abstract class OperationsTestBase extends IntegrationTest {

    protected static final String API = "/api/v1";
    protected static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");
    protected static final long DEPOSIT = 500_000;

    @Autowired protected JdbcClient jdbc;
    @Autowired protected MutableClock clock;
    @Autowired protected UserAccountRepository users;
    @Autowired protected JwtService jwtService;

    protected String manager;
    protected String staff;
    protected String accountant;
    protected long buildingA;
    protected long fall;
    protected long spring;
    protected long r4;
    protected long r2;

    @BeforeEach
    protected void resetOperations() {
        clearAudit();
        jdbc.sql("""
                TRUNCATE family_days, erasure_requests, announcements, room_change_requests, maintenance_request_events, maintenance_request_photos, maintenance_requests, notifications, staff_tasks, utility_shares, utility_room_results, meter_readings, utility_periods, checkout_settlements, refunds, refund_accounts, inspection_records, uploaded_files, capture_tokens, allocation_batches, job_runs,
                         payment_transactions, deposits, invoice_lines, invoices, group_code_failures, bookings,
                         room_applications, roommate_groups, term_room_prices, academic_terms, bed_spaces, rooms,
                         room_types, buildings RESTART IDENTITY CASCADE""").update();
        jdbc.sql("DELETE FROM users WHERE student_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM students").update();
        jdbc.sql("TRUNCATE inspection_items RESTART IDENTITY CASCADE").update();
        jdbc.sql("""
                INSERT INTO inspection_items (code, name, category, scope, sort_order, damage_price) VALUES
                    ('BED', 'Giường', 'Nội thất', 'PERSONAL', 1, 1500000), ('DESK', 'Bàn học', 'Nội thất', 'PERSONAL', 2, 600000),
                    ('WARDROBE', 'Tủ', 'Nội thất', 'PERSONAL', 3, 1200000),
                    ('WARDROBE_KEY', 'Chìa khóa tủ', 'Nội thất', 'PERSONAL', 4, 100000),
                    ('AIR_CON', 'Điều hòa', 'Thiết bị', 'SHARED', 5, 8000000), ('CURTAIN', 'Rèm', 'Thiết bị', 'SHARED', 6, 500000),
                    ('WATER_HEATER', 'Bình nóng lạnh', 'Thiết bị', 'SHARED', 7, 2500000),
                    ('CEILING_LIGHT', 'Đèn trần', 'Chiếu sáng', 'SHARED', 8, 300000),
                    ('WALL_LIGHT', 'Đèn tường', 'Chiếu sáng', 'SHARED', 9, 250000),
                    ('FAUCET', 'Vòi nước', 'Phòng tắm', 'SHARED', 10, 300000), ('SHOWER', 'Vòi sen', 'Phòng tắm', 'SHARED', 11, 500000),
                    ('TOILET', 'Bồn cầu', 'Phòng tắm', 'SHARED', 12, 2000000), ('SINK', 'Lavabo', 'Phòng tắm', 'SHARED', 13, 1000000),
                    ('WALLS', 'Tường và trần', 'Hoàn thiện', 'SHARED', 14, 500000), ('FLOOR', 'Sàn', 'Hoàn thiện', 'SHARED', 15, 500000),
                    ('DOOR', 'Cửa ra vào và khóa số', 'Hoàn thiện', 'SHARED', 16, 3000000),
                    ('WINDOW', 'Cửa sổ và kính', 'Hoàn thiện', 'SHARED', 17, 800000)""").update();
        for (SettingKey key : SettingKey.values()) {
            jdbc.sql("UPDATE system_settings SET value = ? WHERE key = ?").params(key.defaultValue(), key.name()).update();
        }
        clock.set(NOW);
        manager = bearer(Role.DORM_MANAGER);
        staff = bearer(Role.DORM_STAFF);
        accountant = bearer(Role.ACCOUNTANT);
        buildingA = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_A', 'Tòa A') RETURNING id").query(Long.class).single();
        fall = term("FALL", 2026, "ACTIVE", "2026-09-07", "2026-12-31");
        spring = term("SPRING", 2027, "OPEN", "2027-01-04", "2027-04-30");
        r4 = roomType("R4", 4);
        r2 = roomType("R2", 2);
        price(fall, r4, 3_000_000);
        price(spring, r4, 3_000_000);
        price(fall, r2, 4_200_000);
        price(spring, r2, 4_200_000);
    }

    @AfterEach
    protected void resetClock() {
        clearAudit();
        clock.reset();
        jdbc.sql("""
                TRUNCATE family_days, erasure_requests, announcements, utility_shares, utility_room_results, meter_readings, utility_periods, checkout_settlements, refunds, refund_accounts, notifications, inspection_records, allocation_batches, deposits, invoice_lines,
                         invoices, bookings, room_applications, roommate_groups CASCADE""").update();
    }

    /** The log is append-only (slice 15): only tests switch its triggers off. Also after each test, so a broken chain never leaks. */
    protected void clearAudit() {
        jdbc.sql("ALTER TABLE audit_log DISABLE TRIGGER USER").update();
        jdbc.sql("TRUNCATE audit_log, audit_checks RESTART IDENTITY").update();
        jdbc.sql("ALTER TABLE audit_log ENABLE TRIGGER USER").update();
    }

    // ---- fixtures (plain SQL) ----

    protected long term(String season, int year, String status, String start, String end) {
        return jdbc.sql("""
                        INSERT INTO academic_terms (season, year, code, name, start_date, end_date, status)
                        VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(season, year, season + "_" + year, season + year, LocalDate.parse(start), LocalDate.parse(end), status)
                .query(Long.class).single();
    }

    protected long roomType(String code, int capacity) {
        return jdbc.sql("INSERT INTO room_types (code, name, capacity) VALUES (?, ?, ?) RETURNING id")
                .params(code, "Phòng " + capacity + " người", capacity).query(Long.class).single();
    }

    protected void price(long termId, long roomTypeId, long amount) {
        jdbc.sql("INSERT INTO term_room_prices (term_id, room_type_id, price) VALUES (?, ?, ?)")
                .params(termId, roomTypeId, amount).update();
    }

    /** A room on floor 1 of DOM_A with beds B1..B{capacity}, holding every active catalog item. */
    protected long room(long roomTypeId, String number, Gender gender) {
        long id = jdbc.sql("""
                        INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                        VALUES (?, ?, 1, ?, ?) RETURNING id""")
                .params(buildingA, roomTypeId, number, gender.name()).query(Long.class).single();
        jdbc.sql("""
                        INSERT INTO bed_spaces (room_id, label)
                        SELECT ?, 'B' || n FROM generate_series(1, (SELECT capacity FROM room_types WHERE id = ?)) n""")
                .params(id, roomTypeId).update();
        jdbc.sql("""
                        INSERT INTO room_assets (room_id, bed_space_id, item_id)
                        SELECT ?, bs.id, i.id FROM inspection_items i
                        LEFT JOIN bed_spaces bs ON bs.room_id = ? AND i.scope = 'PERSONAL' WHERE i.active""")
                .params(id, id).update();
        return id;
    }

    /** The register's row for an item: of the bed, or of the room when {@code bedLabel} is null. */
    protected long asset(long roomId, String bedLabel, String code) {
        return jdbc.sql("""
                        SELECT a.id FROM room_assets a JOIN inspection_items i ON i.id = a.item_id
                        LEFT JOIN bed_spaces bs ON bs.id = a.bed_space_id
                        WHERE a.room_id = ? AND a.removed_at IS NULL AND i.code = ? AND bs.label IS NOT DISTINCT FROM CAST(? AS text)""")
                .params(roomId, code, bedLabel).query(Long.class).single();
    }

    protected long bed(long roomId, String label) {
        return jdbc.sql("SELECT id FROM bed_spaces WHERE room_id = ? AND label = ?").params(roomId, label)
                .query(Long.class).single();
    }

    protected long student(String code, Gender gender) {
        return student(code, gender, "ACTIVE");
    }

    protected long student(String code, Gender gender, String academicStatus) {
        String email = code.toLowerCase() + "@fpt.edu.vn";
        long id = jdbc.sql("""
                        INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status)
                        VALUES (?, ?, ?, ?, 'K18', 'SE', ?) RETURNING id""")
                .params(code, email, "Sinh viên " + code, gender.name(), academicStatus).query(Long.class).single();
        jdbc.sql("INSERT INTO users (email, student_id, roles, enabled) VALUES (?, ?, ARRAY['STUDENT'], TRUE)")
                .params(email, id).update();
        return id;
    }

    protected String token(long studentId) {
        return "Bearer " + jwtService.issue(users.findByStudentId(studentId).orElseThrow()).token();
    }

    protected long booking(long studentId, long bedId, long termId, String status) {
        return jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date)
                        VALUES (?, ?, ?, ?, CASE WHEN ? = 'CHECKED_IN' THEN (SELECT start_date FROM academic_terms WHERE id = ?) END)
                        RETURNING id""")
                .params(studentId, bedId, termId, status, status, termId).query(Long.class).single();
    }

    protected void heldDeposit(long studentId) {
        jdbc.sql("INSERT INTO deposits (student_id, amount, status, created_at) VALUES (?, ?, 'HELD', now())")
                .params(studentId, DEPOSIT).update();
    }

    protected void setting(SettingKey key, String value) {
        jdbc.sql("UPDATE system_settings SET value = ? WHERE key = ?").params(value, key.name()).update();
    }

    protected String bookingStatus(long bookingId) {
        return jdbc.sql("SELECT status FROM bookings WHERE id = ?").param(bookingId).query(String.class).single();
    }

    protected long count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).single();
    }

    protected List<Map<String, Object>> refunds(long studentId) {
        return jdbc.sql("SELECT kind, amount, booking_id FROM refunds WHERE student_id = ? ORDER BY id").param(studentId)
                .query().listOfRows();
    }

    protected static BigDecimal money(Object o) {
        return (BigDecimal) o;
    }

    protected static Timestamp ts(Instant i) {
        return Timestamp.from(i);
    }

    /** Every active catalog item with the given condition overrides (code → condition), others OK. */
    protected String items(Map<String, String> conditions) {
        List<String> codes = jdbc.sql("SELECT code FROM inspection_items WHERE active ORDER BY sort_order")
                .query(String.class).list();
        return codes.stream().map(c -> "{\"code\":\"%s\",\"condition\":\"%s\"}".formatted(c, conditions.getOrDefault(c, "OK")))
                .collect(Collectors.joining(",", "[", "]"));
    }

    protected String allOk() {
        return items(Map.of());
    }

    // ---- HTTP ----

    protected ResultActions call(String token, String method, String path, String json) throws Exception {
        var request = switch (method) {
            case "GET" -> get(API + path);
            case "POST" -> post(API + path);
            case "PUT" -> put(API + path);
            case "PATCH" -> patch(API + path);
            default -> delete(API + path);
        };
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        if (token != null) {
            request.header("Authorization", token);
        }
        return mvc.perform(request);
    }

    protected ResultActions checkIn(String token, long bookingId, String itemsJson, String photoIdsJson) throws Exception {
        return call(token, "POST", "/admin/bookings/" + bookingId + "/check-in",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":%s}".formatted(itemsJson, photoIdsJson == null ? "[]" : photoIdsJson));
    }

    /**
     * Slice 13: a staff check-out only sends the statement; the student's accept settles it. Returns the accept's
     * result, which carries the same numbers as the v1 check-out did; a check-out that did not go to review (an
     * error, a forced leave) returns as it is.
     */
    protected ResultActions checkOutAndSettle(long bookingId, String body) throws Exception {
        return checkOutAndSettle(staff, bookingId, body);
    }

    protected ResultActions checkOutAndSettle(String token, long bookingId, String body) throws Exception {
        ResultActions checkOut = call(token, "POST", "/admin/bookings/" + bookingId + "/check-out", body);
        if (checkOut.andReturn().getResponse().getStatus() != 200 || !bookingStatus(bookingId).equals("CHECKOUT_REVIEW")) {
            return checkOut;
        }
        long studentId = jdbc.sql("SELECT student_id FROM bookings WHERE id = ?").param(bookingId).query(Long.class).single();
        return call(token(studentId), "POST", "/me/bookings/" + bookingId + "/settlement/accept", null);
    }

    /** A CHECK_IN record with every active item OK except {@code damaged} (pre-existing damage). */
    protected void checkInRecord(long bookingId, String... damaged) {
        jdbc.sql("""
                        INSERT INTO inspection_records (booking_id, kind, items, created_at)
                        SELECT ?, 'CHECK_IN', jsonb_agg(jsonb_build_object('code', code, 'name', name,
                            'condition', CASE WHEN code = ANY (CAST(? AS text[])) THEN 'DAMAGED' ELSE 'OK' END,
                            'damagePrice', damage_price) ORDER BY sort_order), now()
                        FROM inspection_items WHERE active""")
                .params(bookingId, damaged).update();
    }

    protected static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    protected static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }
}
