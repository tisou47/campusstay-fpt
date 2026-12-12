package vn.edu.fpt.campusstay.allocation;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Empty inventory/registration tables, clock pinned at {@link #NOW}, building DOM_A, room type R4 (4 beds) and term
 * SPRING_2027 OPEN. Fixtures are plain SQL.
 */
abstract class AllocationTestBase extends IntegrationTest {

    static final String API = "/api/v1";
    static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");
    static final Duration DAY = Duration.ofDays(1);

    @Autowired JdbcClient jdbc;
    @Autowired MutableClock clock;
    @Autowired UserAccountRepository users;
    @Autowired JwtService jwtService;

    String manager;
    long buildingA;
    long r4;
    long spring;
    private int paidSeq;

    @BeforeEach
    void resetAllocation() {
        jdbc.sql("""
                TRUNCATE notifications, allocation_batches, job_runs, payment_transactions, deposits, invoice_lines, invoices,
                         group_code_failures, bookings, room_applications, roommate_groups, term_room_prices,
                         academic_terms, bed_spaces, rooms, room_types, buildings RESTART IDENTITY CASCADE""").update();
        jdbc.sql("DELETE FROM users WHERE student_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM students").update();
        clock.set(NOW);
        paidSeq = 0;
        manager = bearer(Role.DORM_MANAGER);
        buildingA = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_A', 'Tòa A') RETURNING id").query(Long.class).single();
        r4 = roomType("R4", 4);
        spring = term("OPEN");
    }

    @AfterEach
    void resetClock() {
        clock.reset();
        // Suites that run later (e.g. OtpIT) delete students without clearing applications first.
        jdbc.sql("TRUNCATE notifications, allocation_batches, deposits, invoice_lines, invoices, bookings, room_applications, roommate_groups CASCADE").update();
    }

    long roomType(String code, int capacity) {
        return jdbc.sql("INSERT INTO room_types (code, name, capacity) VALUES (?, ?, ?) RETURNING id")
                .params(code, "Phòng " + capacity + " người", capacity).query(Long.class).single();
    }

    long term(String status) {
        return jdbc.sql("""
                        INSERT INTO academic_terms (season, year, code, name, start_date, end_date, status)
                        VALUES ('SPRING', 2027, 'SPRING_2027', 'Spring2027', '2027-01-04', '2027-04-30', ?) RETURNING id""")
                .param(status).query(Long.class).single();
    }

    /** A room on floor 1 of DOM_A with beds B1..B{capacity}. */
    long room(long roomTypeId, String number, Gender gender) {
        long id = jdbc.sql("""
                        INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                        VALUES (?, ?, 1, ?, ?) RETURNING id""")
                .params(buildingA, roomTypeId, number, gender.name()).query(Long.class).single();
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

    /** A student (with login) of cohort K18, major SE; {@code lifestyle} JSON or null (no survey). */
    long student(String code, Gender gender, String lifestyle) {
        String email = code.toLowerCase() + "@fpt.edu.vn";
        long id = jdbc.sql("""
                        INSERT INTO students (student_code, email, full_name, gender, cohort, major, lifestyle, lifestyle_updated_at)
                        VALUES (?, ?, ?, ?, 'K18', 'SE', CAST(? AS jsonb), ?) RETURNING id""")
                .params(code, email, "Sinh viên " + code, gender.name(), lifestyle, lifestyle == null ? null : Timestamp.from(NOW)).query(Long.class).single();
        jdbc.sql("INSERT INTO users (email, student_id, roles, enabled) VALUES (?, ?, ARRAY['STUDENT'], TRUE)")
                .params(email, id).update();
        return id;
    }

    long student(String code, Gender gender) {
        return student(code, gender, null);
    }

    /** NEW application, paid in time and waiting for allocation; each call pays one minute later. */
    long paidApp(long studentId, long roomTypeId) {
        return app(studentId, roomTypeId, "PAID_WAITING_ALLOCATION", null);
    }

    long app(long studentId, long roomTypeId, String status, Long renewalBedId) {
        Instant paid = NOW.minus(DAY).plusSeconds(60L * ++paidSeq);
        return jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, renewal_bed_space_id,
                            status, hold_expires_at, paid_at, created_at)
                        SELECT s.id, ?, ?, s.gender, ?, ?, ?, ?, ?, ? FROM students s WHERE s.id = ? RETURNING id""")
                .params(spring, roomTypeId, renewalBedId == null ? "NEW" : "RENEWAL", renewalBedId, status,
                        Timestamp.from(NOW.plus(DAY)), status.equals("PENDING_PAYMENT") ? null : Timestamp.from(paid),
                        Timestamp.from(NOW.minus(DAY.multipliedBy(2))), studentId)
                .query(Long.class).single();
    }

    /** Puts the applications in one roommate group led by the first one's student. */
    long group(String code, long... applicationIds) {
        long id = jdbc.sql("""
                        INSERT INTO roommate_groups (code, term_id, room_type_id, gender, leader_student_id)
                        SELECT ?, term_id, room_type_id, gender, student_id FROM room_applications WHERE id = ? RETURNING id""")
                .params(code, applicationIds[0]).query(Long.class).single();
        for (long a : applicationIds) {
            jdbc.sql("UPDATE room_applications SET group_id = ?, group_joined_at = ? WHERE id = ?")
                    .params(id, Timestamp.from(NOW.minus(DAY)), a).update();
        }
        return id;
    }

    long booking(long studentId, long bedId, String status) {
        return jdbc.sql("INSERT INTO bookings (student_id, bed_space_id, term_id, status) VALUES (?, ?, ?, ?) RETURNING id")
                .params(studentId, bedId, spring, status).query(Long.class).single();
    }

    long count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).single();
    }

    String appStatus(long applicationId) {
        return jdbc.sql("SELECT status FROM room_applications WHERE id = ?").param(applicationId).query(String.class).single();
    }

    String batchStatus(long batchId) {
        return jdbc.sql("SELECT status FROM allocation_batches WHERE id = ?").param(batchId).query(String.class).single();
    }

    String token(long studentId) {
        return "Bearer " + jwtService.issue(users.findByStudentId(studentId).orElseThrow()).token();
    }

    // ---- HTTP ----

    ResultActions preview(String token, String json) throws Exception {
        return mvc.perform(post(API + "/admin/terms/" + spring + "/allocation-batches").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json == null ? "{}" : json));
    }

    long previewId() throws Exception {
        return id(preview(manager, null));
    }

    ResultActions postAs(String token, String path, String json) throws Exception {
        var r = post(API + path).header("Authorization", token);
        if (json != null) {
            r.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(r);
    }

    ResultActions getAs(String token, String path) throws Exception {
        return mvc.perform(get(API + path).header("Authorization", token));
    }

    ResultActions commit(long batchId) throws Exception {
        return postAs(manager, "/admin/allocation-batches/" + batchId + "/commit", null);
    }

    static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }
}
