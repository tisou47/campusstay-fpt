package vn.edu.fpt.campusstay.registration;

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

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Every test starts from empty inventory/registration tables, the business clock pinned at {@link #NOW},
 * building DOM_A, FALL_2026 ACTIVE (the previous term) and SPRING_2027 OPEN inside its new-registration window.
 */
abstract class RegistrationTestBase extends IntegrationTest {

    static final String API = "/api/v1";
    static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");
    static final Duration DAY = Duration.ofDays(1);

    @Autowired JdbcClient jdbc;
    @Autowired MutableClock clock;
    @Autowired UserAccountRepository users;
    @Autowired JwtService jwtService;

    String manager;
    long buildingA;
    long fall;
    long spring;

    @BeforeEach
    void resetRegistration() {
        jdbc.sql("""
                TRUNCATE notifications, job_runs, payment_transactions, deposits, invoice_lines, invoices, group_code_failures, bookings, room_applications, roommate_groups, term_room_prices,
                         academic_terms, bed_spaces, rooms, room_types, buildings RESTART IDENTITY CASCADE""").update();
        jdbc.sql("DELETE FROM users WHERE student_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM students").update();
        clock.set(NOW);
        manager = bearer(Role.DORM_MANAGER);
        buildingA = building("DOM_A");
        fall = term("FALL", 2026, "ACTIVE", LocalDate.parse("2026-09-07"), LocalDate.parse("2026-12-31"),
                Instant.parse("2026-07-01T01:00:00Z"), Instant.parse("2026-07-15T10:00:00Z"),
                Instant.parse("2026-07-20T01:00:00Z"), Instant.parse("2026-08-20T10:00:00Z"));
        spring = term("SPRING", 2027, "OPEN", LocalDate.parse("2027-01-04"), LocalDate.parse("2027-04-30"),
                NOW.minus(DAY.multipliedBy(10)), NOW.minus(DAY.multipliedBy(5)),
                NOW.minus(DAY.multipliedBy(5)), NOW.plus(DAY.multipliedBy(5)));
    }

    @AfterEach
    void resetClock() {
        clock.reset();
        jdbc.sql("TRUNCATE notifications").update(); // suites that run later delete students
    }

    /** Moves the clock into SPRING_2027's renewal window. */
    void inRenewalWindow() {
        clock.set(NOW.minus(DAY.multipliedBy(7)));
    }

    // ---- fixtures (plain SQL) ----

    long building(String code) {
        return jdbc.sql("INSERT INTO buildings (code, name) VALUES (?, ?) RETURNING id").params(code, "Tòa " + code)
                .query(Long.class).single();
    }

    long roomType(String code, int capacity) {
        return jdbc.sql("INSERT INTO room_types (code, name, capacity) VALUES (?, ?, ?) RETURNING id")
                .params(code, "Phòng " + capacity + " người", capacity).query(Long.class).single();
    }

    /** A room with beds B1..B{capacity} of its type. */
    long room(long buildingId, long roomTypeId, String number, Gender gender) {
        long id = jdbc.sql("""
                        INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                        VALUES (?, ?, 1, ?, ?) RETURNING id""")
                .params(buildingId, roomTypeId, number, gender.name()).query(Long.class).single();
        jdbc.sql("""
                        INSERT INTO bed_spaces (room_id, label)
                        SELECT ?, 'B' || n FROM generate_series(1, (SELECT capacity FROM room_types WHERE id = ?)) n""")
                .params(id, roomTypeId).update();
        return id;
    }

    long bed(long roomId, String label) {
        return jdbc.sql("SELECT id FROM bed_spaces WHERE room_id = ? AND label = ?").params(roomId, label)
                .query(Long.class).single();
    }

    void price(long termId, long roomTypeId, long amount) {
        jdbc.sql("INSERT INTO term_room_prices (term_id, room_type_id, price) VALUES (?, ?, ?)")
                .params(termId, roomTypeId, amount).update();
    }

    long term(String season, int year, String status, LocalDate start, LocalDate end,
              Instant renewalOpen, Instant renewalClose, Instant registrationOpen, Instant registrationClose) {
        return jdbc.sql("""
                        INSERT INTO academic_terms (season, year, code, name, start_date, end_date, renewal_open_at,
                            renewal_close_at, registration_open_at, registration_close_at, status)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(season, year, season + "_" + year, season + year, start, end, ts(renewalOpen),
                        ts(renewalClose), ts(registrationOpen), ts(registrationClose), status)
                .query(Long.class).single();
    }

    long student(String code, Gender gender) {
        return student(code, gender, "ACTIVE");
    }

    /** A student and their login account. */
    long student(String code, Gender gender, String academicStatus) {
        String email = code.toLowerCase() + "@fpt.edu.vn";
        long id = jdbc.sql("""
                        INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status)
                        VALUES (?, ?, ?, ?, 'K18', 'SE', ?) RETURNING id""")
                .params(code, email, "Sinh viên " + code, gender.name(), academicStatus).query(Long.class).single();
        jdbc.sql("INSERT INTO users (email, student_id, roles, enabled) VALUES (?, ?, ARRAY['STUDENT'], TRUE)")
                .params(email, id).update();
        return id;
    }

    String token(long studentId) {
        return "Bearer " + jwtService.issue(users.findByStudentId(studentId).orElseThrow()).token();
    }

    long booking(long studentId, long bedId, long termId, String status) {
        return jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status) VALUES (?, ?, ?, ?) RETURNING id""")
                .params(studentId, bedId, termId, status).query(Long.class).single();
    }

    /** An application written straight to the table (bypasses every rule), for usage checks. */
    long application(long studentId, long termId, long roomTypeId, Long renewalBedId, String status) {
        return jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type,
                            renewal_bed_space_id, status, hold_expires_at, created_at)
                        SELECT s.id, ?, ?, s.gender, ?, ?, ?, ?, ? FROM students s WHERE s.id = ? RETURNING id""")
                .params(termId, roomTypeId, renewalBedId == null ? "NEW" : "RENEWAL", renewalBedId, status,
                        ts(NOW.plus(DAY)), ts(NOW), studentId)
                .query(Long.class).single();
    }

    static Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }

    // ---- HTTP ----

    ResultActions call(String token, String method, String path, String json) throws Exception {
        var request = switch (method) {
            case "GET" -> get(API + path);
            case "POST" -> post(API + path);
            case "PUT" -> put(API + path);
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

    ResultActions applyNew(String token, long roomTypeId) throws Exception {
        return call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d}""".formatted(roomTypeId));
    }

    static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    /** Remaining slots per the manager's quota table. */
    long adminRemaining(long termId, long roomTypeId, Gender gender) throws Exception {
        List<Number> found = read(call(manager, "GET", "/admin/terms/" + termId + "/quota", null),
                "$[?(@.roomTypeId == %d && @.gender == '%s')].remaining".formatted(roomTypeId, gender));
        assertThat(found).hasSize(1);
        return found.getFirst().longValue();
    }

    /** Remaining slots as the student sees them; asserts it matches the manager's table (spec test 13). */
    long remaining(String studentToken, long roomTypeId, Gender gender) throws Exception {
        List<Number> found = read(call(studentToken, "GET", "/me/registration", null),
                "$.roomTypes[?(@.id == %d)].remaining".formatted(roomTypeId));
        assertThat(found).hasSize(1);
        long seen = found.getFirst().longValue();
        assertThat(adminRemaining(spring, roomTypeId, gender)).as("quota table = student view").isEqualTo(seen);
        return seen;
    }
}
