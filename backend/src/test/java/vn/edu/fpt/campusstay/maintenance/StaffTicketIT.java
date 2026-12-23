package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A repair ticket a room check opens: nobody reported it, nobody confirms it (spec 2026-12-23-kiem-tra-phong §4.4). */
class StaffTicketIT extends MaintenanceTestBase {

    @Autowired MaintenanceService service;
    @Autowired JobRunner jobs;

    long a;
    long desk;
    long run;

    @BeforeEach
    void anOpenRun() {
        a = livingStudent("SE300001", room101);
        desk = asset(room101, "B1", "DESK");
        long schedule = jdbc.sql("""
                        INSERT INTO check_schedules (name, building_id, scope, repeat, first_on, days, status, created_at)
                        VALUES ('Kiểm tra tháng 12', ?, 'ALL', 'ONCE', DATE '2026-12-09', 3, 'DONE', ?) RETURNING id""")
                .params(buildingA, ts(NOW)).query(Long.class).single();
        run = jdbc.sql("""
                        INSERT INTO check_runs (schedule_id, starts_on, due_on, created_at)
                        VALUES (?, DATE '2026-12-09', DATE '2026-12-11', ?) RETURNING id""")
                .params(schedule, ts(NOW)).query(Long.class).single();
    }

    String field(long id, String column) {
        return jdbc.sql("SELECT " + column + "::text FROM maintenance_requests WHERE id = ?").param(id).query(String.class)
                .optional().orElse(null);
    }

    void setStatus(long id, String status) {
        jdbc.sql("UPDATE maintenance_requests SET status = ? WHERE id = ?").params(status, id).update();
    }

    @Test
    void opensOncePerAsset() throws Exception {
        long id = service.openByStaff(room101, desk, run, "Gãy chân bàn");
        assertThat(field(id, "status")).isEqualTo("OPEN");
        assertThat(field(id, "urgency")).isEqualTo("NORMAL");
        assertThat(field(id, "staff_may_enter")).isEqualTo("false");
        assertThat(field(id, "description")).isEqualTo("KP-%06d · Bàn học (B1): Gãy chân bàn".formatted(run));
        for (String status : List.of("OPEN", "IN_PROGRESS", "RESOLVED")) {
            setStatus(id, status);
            assertThat(service.openByStaff(room101, desk, run, "Gãy chân bàn")).as(status).isNull();
        }
        setStatus(id, "CLOSED");
        assertThat(service.openByStaff(room101, desk, run, "Gãy chân bàn")).isNotNull();
    }

    @Test
    void theStudentsTicketCounts() throws Exception {
        long id = newRequest(a, body("FURNITURE", "NORMAL", List.of()).replace("\"photoIds\"", "\"assetId\":" + desk + ",\"photoIds\""));
        assertThat(service.openByStaff(room101, desk, run, "Gãy chân bàn")).isNull();
        setStatus(id, "CANCELLED");
        assertThat(service.openByStaff(room101, desk, run, "Gãy chân bàn")).isNotNull();
    }

    @ParameterizedTest
    @CsvSource({"WARDROBE,B2,FURNITURE", "AIR_CON,,ELECTRICAL", "CEILING_LIGHT,,ELECTRICAL", "FAUCET,,PLUMBING", "DOOR,,OTHER", "CURTAIN,,FURNITURE"})
    void categoryFollowsTheItem(String item, String bed, String category) {
        long id = service.openByStaff(room101, asset(room101, bed, item), run, null);
        assertThat(field(id, "category")).isEqualTo(category);
        assertThat(field(id, "description")).doesNotContain("null").doesNotEndWith(":");
    }

    @Test
    void resolvingClosesAtOnce() throws Exception {
        jdbc.sql("UPDATE room_assets SET condition = 'DAMAGED' WHERE id = ?").param(desk).update();
        long id = service.openByStaff(room101, desk, run, "Gãy chân bàn");
        call(manager, "POST", ADMIN + "/" + id + "/take", null).andExpect(status().isOk());
        call(manager, "POST", ADMIN + "/" + id + "/resolve", "{\"note\":\"Đã thay chân bàn\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("CLOSED")).andExpect(jsonPath("$.request.confirmBy").isEmpty())
                .andExpect(jsonPath("$.request.resolvedAt").isNotEmpty())
                .andExpect(jsonPath("$.events[2].kind").value("RESOLVED")).andExpect(jsonPath("$.actions", hasSize(0)));
        assertThat(field(id, "closed_at")).isNotNull();
        assertThat(jdbc.sql("SELECT condition FROM room_assets WHERE id = ?").param(desk).query(String.class).single()).isEqualTo("OK");
        clock.set(NOW.plus(Duration.ofDays(10)));
        jobs.tick(clock.instant(), true);
        assertThat(count("SELECT count(*) FROM maintenance_request_events WHERE request_id = ? AND kind = 'AUTO_CLOSED'", id)).isZero();
        assertThat(count("SELECT count(*) FROM notifications")).isZero();
    }

    @Test
    void staffTicketReadsEverywhere() throws Exception {
        long id = service.openByStaff(room101, desk, run, "Gãy chân bàn");
        String code = "KP-%06d".formatted(run);
        for (String staffPath : List.of(ADMIN + "?page=0&size=20", ADMIN + "/" + id)) {
            String at = staffPath.contains("?") ? "$.items[0]" : "$.request";
            call(staff, "GET", staffPath, null).andExpect(status().isOk())
                    .andExpect(jsonPath(at + ".reporterName").value("Cán bộ KTX")).andExpect(jsonPath(at + ".reporterCode").isEmpty())
                    .andExpect(jsonPath(at + ".checkRunCode").value(code));
        }
        call(token(a), "GET", ME, null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].reporterName").value("Cán bộ KTX"));
        call(token(a), "GET", ME + "/" + id, null).andExpect(status().isOk()).andExpect(jsonPath("$.actions", hasSize(0)))
                .andExpect(jsonPath("$.request.checkRunCode").value(code));
        for (String action : List.of("cancel", "confirm", "reopen")) {
            call(token(a), "POST", ME + "/" + id + "/" + action, action.equals("reopen") ? "{\"reason\":\"Vẫn còn hỏng\"}" : null)
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_REPORTER"));
        }
        long other = livingStudent("SE300002", room102);
        call(token(other), "GET", ME + "/" + id, null).andExpect(status().isNotFound());
        call(token(other), "GET", ME, null).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void takeAssignNoteCancel() throws Exception {
        long id = service.openByStaff(room101, desk, run, "Gãy chân bàn");
        long holder = staffUser(Role.DORM_STAFF).id();
        call(manager, "POST", ADMIN + "/" + id + "/assign", "{\"assigneeId\":" + holder + "}").andExpect(status().isOk());
        call(manager, "POST", ADMIN + "/" + id + "/notes", "{\"note\":\"Chờ vật tư\"}").andExpect(status().isOk());
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Ghi nhầm phòng\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("CANCELLED"));
        assertThat(count("SELECT count(*) FROM notifications")).isZero();
        assertThat(count("SELECT count(*) FROM audit_log WHERE action LIKE 'MAINTENANCE_%'")).isEqualTo(3);
    }

    /** Nobody ever lived there, so only the ticket holds the room. */
    @Test
    void aRoomWithATicketIsNotDeleted() throws Exception {
        service.openByStaff(room102, asset(room102, null, "DOOR"), run, "Kẹt khóa");
        call(manager, "DELETE", "/admin/rooms/" + room102, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));
    }
}
