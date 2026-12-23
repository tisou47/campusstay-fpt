package vn.edu.fpt.campusstay.roomcheck;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CheckScheduleIT extends CheckTestBase {

    @Test
    void createdAndListed() throws Exception {
        long id = schedule("OCCUPIED", "MONTHLY", "2026-12-15", 5);
        schedules().andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].name").value("Kiểm tra tòa A")).andExpect(jsonPath("$[0].buildingCode").value("DOM_A"))
                .andExpect(jsonPath("$[0].scope").value("OCCUPIED")).andExpect(jsonPath("$[0].repeat").value("MONTHLY"))
                .andExpect(jsonPath("$[0].firstOn").value("2026-12-15")).andExpect(jsonPath("$[0].nextOn").value("2026-12-15"))
                .andExpect(jsonPath("$[0].days").value(5)).andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].openRunId").isEmpty());
    }

    @Test
    void roles() throws Exception {
        long id = schedule("ALL", "ONCE", "2026-12-15", 5);
        for (String who : new String[] {staff, bearer(Role.SUPER_ADMIN)}) {
            call(who, "POST", SCHEDULES, body("ALL", "ONCE", "2026-12-15", 5)).andExpect(status().isForbidden());
            call(who, "PUT", SCHEDULES + "/" + id, body("ALL", "ONCE", "2026-12-16", 5)).andExpect(status().isForbidden());
            call(who, "POST", SCHEDULES + "/" + id + "/pause", null).andExpect(status().isForbidden());
            call(who, "POST", SCHEDULES + "/" + id + "/resume", "{}").andExpect(status().isForbidden());
        }
        call(bearer(Role.SUPER_ADMIN), "GET", SCHEDULES, null).andExpect(status().isForbidden());
        call(token(student("SE400001", Gender.MALE)), "GET", SCHEDULES, null).andExpect(status().isForbidden());
    }

    @Test
    void validation() throws Exception {
        String good = body("ALL", "ONCE", "2026-12-10", 5);
        for (String bad : new String[] {good.replace("Kiểm tra tòa A", " a "), good.replace("Kiểm tra tòa A", "x".repeat(101)),
                body("ALL", "ONCE", "2026-12-10", 0), body("ALL", "ONCE", "2026-12-10", 31), body("ALL", "ONCE", "2026-12-09", 5),
                body("SOME", "ONCE", "2026-12-10", 5), body("ALL", "DAILY", "2026-12-10", 5),
                good.replaceAll("\"buildingId\":\\d+,", ""), good.replace("\"startOn\":\"2026-12-10\",", "")}) {
            call(manager, "POST", SCHEDULES, bad).andExpect(status().isBadRequest());
        }
        call(manager, "POST", SCHEDULES, good.replaceAll("\"buildingId\":\\d+", "\"buildingId\":99999")).andExpect(status().isNotFound());
        call(manager, "POST", SCHEDULES, body("ALL", "TERMLY", "2027-01-02", 5)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DATE_NOT_IN_TERM"));
        assertThat(count("SELECT count(*) FROM check_schedules")).isZero();
    }

    @Test
    void buildingWithASchedule_cannotBeDeleted() throws Exception {
        schedule("ALL", "WEEKLY", "2026-12-20", 3);
        call(manager, "DELETE", "/admin/buildings/" + buildingA, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));
    }

    @Test
    void editKeepsTheOpenRun() throws Exception {
        room(r4, "101", Gender.MALE);
        long id = schedule("ALL", "WEEKLY", "2026-12-10", 3);
        tickAfter(1);
        long run = lastRun();
        call(manager, "PUT", SCHEDULES + "/" + id, body("EMPTY", "WEEKLY", "2026-12-20", 7)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nextOn").value("2026-12-20")).andExpect(jsonPath("$.firstOn").value("2026-12-20"))
                .andExpect(jsonPath("$.openRunId").value(run)).andExpect(jsonPath("$.openRunCode").value("KP-%06d".formatted(run)));
        assertThat(jdbc.sql("SELECT due_on::text FROM check_runs WHERE id = ?").param(run).query(String.class).single()).isEqualTo("2026-12-12");
        assertThat(roomsOf(run)).containsExactly("101");
    }

    /** The first date is already past; changing only the name must not ask for a new one or shift the rhythm. */
    @Test
    void editWithoutNewDate() throws Exception {
        long id = schedule("ALL", "WEEKLY", "2026-12-10", 3);
        tickAfter(1);
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "WEEKLY", "2026-12-10", 4)).andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(4)).andExpect(jsonPath("$.nextOn").value("2026-12-17"));
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "MONTHLY", "2026-12-10", 4)).andExpect(status().isBadRequest());
        call(manager, "PUT", SCHEDULES + "/999", body("ALL", "WEEKLY", "2026-12-20", 4)).andExpect(status().isNotFound());
    }

    @Test
    void pauseAndResume() throws Exception {
        long id = schedule("ALL", "WEEKLY", "2026-12-12", 3);
        String path = SCHEDULES + "/" + id;
        call(manager, "POST", path + "/pause", null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAUSED"));
        call(manager, "POST", path + "/pause", null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        call(manager, "POST", path + "/resume", "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.nextOn").value("2026-12-12"));
        call(manager, "POST", path + "/pause", null).andExpect(status().isOk());
        tickAfter(5);
        assertThat(count("SELECT count(*) FROM check_runs")).isZero();
        call(manager, "POST", path + "/resume", "{}").andExpect(status().isBadRequest());
        call(manager, "POST", path + "/resume", "{\"startOn\":\"2026-12-14\"}").andExpect(status().isBadRequest());
        call(manager, "POST", path + "/resume", "{\"startOn\":\"2026-12-16\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.nextOn").value("2026-12-16")).andExpect(jsonPath("$.firstOn").value("2026-12-16"));
    }

    @Test
    void finishedCannotResume() throws Exception {
        room(r4, "101", Gender.MALE);
        long id = schedule("ALL", "ONCE", "2026-12-10", 3);
        tickAfter(1);
        schedules().andExpect(jsonPath("$[0].status").value("DONE")).andExpect(jsonPath("$[0].nextOn").isEmpty());
        call(manager, "POST", SCHEDULES + "/" + id + "/resume", "{\"startOn\":\"2026-12-20\"}").andExpect(status().isConflict());
        call(manager, "POST", SCHEDULES + "/" + id + "/pause", null).andExpect(status().isConflict());
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "ONCE", "2026-12-20", 3)).andExpect(status().isConflict());
    }

    @Test
    void auditRows() throws Exception {
        long id = schedule("ALL", "WEEKLY", "2026-12-12", 3);
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "WEEKLY", "2026-12-12", 4));
        call(manager, "POST", SCHEDULES + "/" + id + "/pause", null);
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE target_type = 'CHECK_SCHEDULE' ORDER BY id").query(String.class).list())
                .containsExactly("CHECK_SCHEDULE_CREATE", "CHECK_SCHEDULE_UPDATE", "CHECK_SCHEDULE_UPDATE");
    }
}
