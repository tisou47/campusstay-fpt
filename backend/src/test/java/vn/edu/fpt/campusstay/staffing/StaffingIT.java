package vn.edu.fpt.campusstay.staffing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec nhan-vien-theo-khu 5.1, 5.2, 5.5.1 and plan decisions 1–3, 6. The clock is Wednesday 09/12/2026 10:00 in Vietnam,
 * in the week of Monday 07/12.
 */
class StaffingIT extends OperationsTestBase {

    private static final String BASE = "/admin/staffing";
    private static final String THIS_WEEK = "2026-12-07";
    private static final String LAST_WEEK = "2026-11-30";
    private static final String NEXT_WEEK = "2026-12-14";
    private static final String MORNING = "[{\"weekday\":3,\"startsAt\":\"08:00\",\"endsAt\":\"16:00\"}]";

    private record Person(long id, String token) {}

    private Person boss;
    private long buildingB;

    @BeforeEach
    void staffing() {
        boss = person("Quản lý", Role.DORM_MANAGER);
        buildingB = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_B', 'Tòa B') RETURNING id").query(Long.class).single();
    }

    private Person person(String fullName, Role... roles) {
        UserAccount u = new UserAccount(UUID.randomUUID() + "@fpt.edu.vn", null, Set.of(roles));
        u.setFullName(fullName);
        users.save(u);
        return new Person(u.getId(), "Bearer " + jwtService.issue(u).token());
    }

    private ResultActions board(String token, String week) throws Exception {
        return call(token, "GET", BASE + (week == null ? "" : "?week=" + week), null);
    }

    private static String one(long id) {
        return "$.people[?(@.id == " + id + ")]";
    }

    private ResultActions buildings(long userId, Long... ids) throws Exception {
        StringBuilder list = new StringBuilder();
        for (Long id : ids) {
            list.append(list.isEmpty() ? "" : ",").append(id);
        }
        return call(boss.token(), "PUT", BASE + "/" + userId + "/buildings", "{\"buildingIds\":[" + list + "]}");
    }

    private ResultActions template(long userId, String shifts) throws Exception {
        return call(boss.token(), "PUT", BASE + "/" + userId + "/template", "{\"shifts\":" + shifts + "}");
    }

    private ResultActions week(long userId, String monday, String shifts) throws Exception {
        return call(boss.token(), "PUT", BASE + "/" + userId + "/weeks/" + monday, "{\"shifts\":" + shifts + "}");
    }

    @Test
    void theBoard_listsStaffAndManagers_withBuildingsShiftsAndWhoIsOnDutyNow() throws Exception {
        Person an = person("An", Role.DORM_STAFF);
        Person binh = person("Bình", Role.DORM_STAFF);
        Person admin = person("Quản trị", Role.SUPER_ADMIN);
        buildings(an.id(), buildingA, buildingB).andExpect(status().isNoContent());
        template(an.id(), MORNING).andExpect(status().isNoContent());

        board(staff, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.week").value(THIS_WEEK))
                .andExpect(jsonPath("$.editable").value(false)) // staff only read
                .andExpect(jsonPath(one(an.id()) + ".fullName", contains("An")))
                .andExpect(jsonPath(one(an.id()) + ".onDuty", contains(true)))
                .andExpect(jsonPath(one(an.id()) + ".heldTickets", contains(0)))
                .andExpect(jsonPath(one(an.id()) + ".custom", contains(false)))
                .andExpect(jsonPath(one(an.id()) + ".buildings[*].code", contains("DOM_A", "DOM_B")))
                .andExpect(jsonPath(one(an.id()) + ".shifts[0].startsAt", contains("08:00")))
                .andExpect(jsonPath(one(an.id()) + ".shifts[0].endsAt", contains("16:00")))
                .andExpect(jsonPath(one(an.id()) + ".template[0].weekday", contains(3)))
                .andExpect(jsonPath(one(binh.id()) + ".onDuty", contains(false)))
                .andExpect(jsonPath(one(binh.id()) + ".shifts[*]", empty()))
                .andExpect(jsonPath(one(admin.id()), empty()))
                .andExpect(jsonPath(one(boss.id()) + ".fullName", contains("Quản lý")));
        // Sorted by name: An before Bình.
        String body = board(boss.token(), null).andReturn().getResponse().getContentAsString();
        assertThat(body.indexOf("\"fullName\":\"An\"")).isLessThan(body.indexOf("\"fullName\":\"Bình\""));
        call(boss.token(), "GET", BASE + "/me", null).andExpect(status().isOk()).andExpect(jsonPath("$.buildings", empty()));
        call(an.token(), "GET", BASE + "/me", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.buildings[*].code", contains("DOM_A", "DOM_B")));
    }

    @Test
    void anyDay_meansItsWeek_andOnlyAManagerEditsAWeekNotPassed() throws Exception {
        board(boss.token(), "2026-12-12").andExpect(jsonPath("$.week").value(THIS_WEEK)).andExpect(jsonPath("$.editable").value(true));
        board(boss.token(), NEXT_WEEK).andExpect(jsonPath("$.editable").value(true));
        board(boss.token(), LAST_WEEK).andExpect(jsonPath("$.week").value(LAST_WEEK)).andExpect(jsonPath("$.editable").value(false));
        board(bearer(Role.SUPER_ADMIN), null).andExpect(status().isOk()).andExpect(jsonPath("$.editable").value(true));
        board(bearer(Role.STUDENT), null).andExpect(status().isForbidden());
        Person an = person("An", Role.DORM_STAFF);
        call(staff, "PUT", BASE + "/" + an.id() + "/template", "{\"shifts\":" + MORNING + "}").andExpect(status().isForbidden());
        call(staff, "PUT", BASE + "/" + an.id() + "/buildings", "{\"buildingIds\":[]}").andExpect(status().isForbidden());
    }

    @Test
    void aTemplate_startsThisWeek_soWeeksPassedKeepTheirOldShifts() throws Exception {
        Person an = person("An", Role.DORM_STAFF);
        template(an.id(), MORNING).andExpect(status().isNoContent());
        board(boss.token(), LAST_WEEK).andExpect(jsonPath(one(an.id()) + ".shifts[*]", empty()));
        board(boss.token(), NEXT_WEEK).andExpect(jsonPath(one(an.id()) + ".shifts[0].startsAt", contains("08:00")));

        clock.set(Instant.parse("2026-12-16T03:00:00Z")); // a week later
        template(an.id(), "[{\"weekday\":3,\"startsAt\":\"14:00\",\"endsAt\":\"22:00\"}]").andExpect(status().isNoContent());
        board(boss.token(), THIS_WEEK).andExpect(jsonPath(one(an.id()) + ".shifts[0].startsAt", contains("08:00")))
                .andExpect(jsonPath(one(an.id()) + ".template[0].startsAt", contains("08:00")));
        board(boss.token(), NEXT_WEEK).andExpect(jsonPath(one(an.id()) + ".shifts[0].startsAt", contains("14:00")));
        // Saved twice in one week: one template for that week, the last one.
        template(an.id(), MORNING).andExpect(status().isNoContent());
        board(boss.token(), NEXT_WEEK).andExpect(jsonPath(one(an.id()) + ".shifts[0].startsAt", contains("08:00")));
        assertThat(count("SELECT count(*) FROM staff_schedules WHERE user_id = ? AND is_template", an.id())).isEqualTo(2);
    }

    @Test
    void aWeekOfItsOwn_overridesTheTemplate_emptyMeansOff_andGoesBack() throws Exception {
        Person an = person("An", Role.DORM_STAFF);
        template(an.id(), MORNING).andExpect(status().isNoContent());
        week(an.id(), NEXT_WEEK, "[{\"weekday\":5,\"startsAt\":\"22:00\",\"endsAt\":\"06:00\"}]").andExpect(status().isNoContent());
        board(boss.token(), NEXT_WEEK).andExpect(jsonPath(one(an.id()) + ".custom", contains(true)))
                .andExpect(jsonPath(one(an.id()) + ".shifts[0].weekday", contains(5)))
                .andExpect(jsonPath(one(an.id()) + ".template[0].weekday", contains(3)));
        week(an.id(), THIS_WEEK, "[]").andExpect(status().isNoContent());
        board(boss.token(), THIS_WEEK).andExpect(jsonPath(one(an.id()) + ".custom", contains(true)))
                .andExpect(jsonPath(one(an.id()) + ".shifts[*]", empty()))
                .andExpect(jsonPath(one(an.id()) + ".onDuty", contains(false)));
        call(boss.token(), "DELETE", BASE + "/" + an.id() + "/weeks/" + THIS_WEEK, null).andExpect(status().isNoContent());
        board(boss.token(), THIS_WEEK).andExpect(jsonPath(one(an.id()) + ".custom", contains(false)))
                .andExpect(jsonPath(one(an.id()) + ".onDuty", contains(true)));
    }

    @Test
    void lastWeeksSundayNight_isStillDutyOnMondayMorning_whateverThisWeekSays() throws Exception {
        Person an = person("An", Role.DORM_STAFF);
        template(an.id(), "[{\"weekday\":7,\"startsAt\":\"22:00\",\"endsAt\":\"06:00\"}]").andExpect(status().isNoContent());
        week(an.id(), NEXT_WEEK, "[]").andExpect(status().isNoContent());
        clock.set(Instant.parse("2026-12-13T22:59:00Z")); // Monday 14/12 05:59 in Vietnam
        board(boss.token(), null).andExpect(jsonPath("$.week").value(NEXT_WEEK)).andExpect(jsonPath(one(an.id()) + ".onDuty", contains(true)));
        clock.set(Instant.parse("2026-12-13T23:00:00Z")); // 06:00: the shift has ended
        board(boss.token(), null).andExpect(jsonPath(one(an.id()) + ".onDuty", contains(false)));
    }

    @Test
    void badInput_isRefusedWithItsCode_andNothingIsSaved() throws Exception {
        Person an = person("An", Role.DORM_STAFF);
        week(an.id(), "2026-12-08", "[]").andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("WEEK_NOT_MONDAY"));
        week(an.id(), LAST_WEEK, "[]").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("WEEK_PASSED"));
        call(boss.token(), "DELETE", BASE + "/" + an.id() + "/weeks/" + LAST_WEEK, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WEEK_PASSED"));
        template(an.id(), "[{\"weekday\":7,\"startsAt\":\"22:00\",\"endsAt\":\"06:00\"},{\"weekday\":1,\"startsAt\":\"05:00\",\"endsAt\":\"08:00\"}]")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("SHIFTS_OVERLAP"))
                .andExpect(jsonPath("$.message").value("Các ca trực bị chồng giờ nhau"));
        template(an.id(), "[{\"weekday\":8,\"startsAt\":\"08:00\",\"endsAt\":\"16:00\"}]")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("SHIFT_INVALID"));
        template(an.id(), "[" + ("{\"weekday\":1,\"startsAt\":\"08:00\",\"endsAt\":\"09:00\"},".repeat(22)).replaceAll(",$", "") + "]")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TOO_MANY_SHIFTS"));
        long inactive = jdbc.sql("INSERT INTO buildings (code, name, active) VALUES ('DOM_C', 'Tòa C', FALSE) RETURNING id").query(Long.class).single();
        buildings(an.id(), buildingA, inactive).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("BUILDING_INVALID"));
        buildings(an.id(), 99_999L).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("BUILDING_INVALID"));
        assertThat(count("SELECT count(*) FROM staff_schedules WHERE user_id = ?", an.id())).isZero();
        assertThat(count("SELECT count(*) FROM staff_buildings WHERE user_id = ?", an.id())).isZero();

        // Closed after they got it: they keep it, and the rest still saves.
        jdbc.sql("UPDATE buildings SET active = TRUE WHERE id = ?").param(inactive).update();
        buildings(an.id(), inactive).andExpect(status().isNoContent());
        jdbc.sql("UPDATE buildings SET active = FALSE WHERE id = ?").param(inactive).update();
        buildings(an.id(), inactive, buildingA).andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM staff_buildings WHERE user_id = ?", an.id())).isEqualTo(2);
        jdbc.sql("DELETE FROM staff_buildings WHERE user_id = ?").param(an.id()).update();

        long studentUser = jdbc.sql("SELECT id FROM users WHERE student_id = ?").param(student("SE180001", Gender.MALE)).query(Long.class).single();
        for (long nobody : new long[]{person("Quản trị", Role.SUPER_ADMIN).id(), studentUser, 99_999}) {
            template(nobody, MORNING).andExpect(status().isNotFound());
        }
    }

    @Test
    void aCustomWeek_mayNotMeetTheShiftsOfTheWeeksAroundIt() throws Exception {
        Person an = person("An", Role.DORM_STAFF);
        template(an.id(), "[{\"weekday\":7,\"startsAt\":\"22:00\",\"endsAt\":\"06:00\"}]").andExpect(status().isNoContent());
        week(an.id(), NEXT_WEEK, "[{\"weekday\":1,\"startsAt\":\"05:00\",\"endsAt\":\"08:00\"}]")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("SHIFTS_OVERLAP"));
        week(an.id(), NEXT_WEEK, "[{\"weekday\":1,\"startsAt\":\"06:00\",\"endsAt\":\"08:00\"}]").andExpect(status().isNoContent());
    }

    @Test
    void gaps_nameActiveBuildingsWithNobody_orNobodyOnShiftThisWeek_lockedAccountsDoNotCount() throws Exception {
        jdbc.sql("INSERT INTO buildings (code, name, active) VALUES ('DOM_C', 'Tòa C', FALSE)").update();
        Person an = person("An", Role.DORM_STAFF);
        buildings(an.id(), buildingB).andExpect(status().isNoContent());
        board(boss.token(), null).andExpect(jsonPath("$.gaps", hasSize(2)))
                .andExpect(jsonPath("$.gaps[0].buildingCode").value("DOM_A")).andExpect(jsonPath("$.gaps[0].kind").value("NO_STAFF"))
                .andExpect(jsonPath("$.gaps[1].buildingCode").value("DOM_B")).andExpect(jsonPath("$.gaps[1].kind").value("NO_SHIFT"));
        template(an.id(), MORNING).andExpect(status().isNoContent());
        board(boss.token(), null).andExpect(jsonPath("$.gaps[*].buildingCode", contains("DOM_A")));
        jdbc.sql("UPDATE users SET enabled = FALSE WHERE id = ?").param(an.id()).update();
        board(boss.token(), null).andExpect(jsonPath(one(an.id()), empty()))
                .andExpect(jsonPath("$.gaps[*].kind", contains("NO_STAFF", "NO_STAFF")));
        // Locking keeps buildings and shifts (decision 6).
        assertThat(count("SELECT count(*) FROM staff_buildings WHERE user_id = ?", an.id())).isEqualTo(1);
    }

    @Test
    void everyChange_isAudited() throws Exception {
        Person an = person("An", Role.DORM_STAFF);
        buildings(an.id(), buildingA).andExpect(status().isNoContent());
        template(an.id(), MORNING).andExpect(status().isNoContent());
        week(an.id(), NEXT_WEEK, "[]").andExpect(status().isNoContent());
        call(boss.token(), "DELETE", BASE + "/" + an.id() + "/weeks/" + NEXT_WEEK, null).andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE target_type = 'ACCOUNT' AND target_id = ? ORDER BY id")
                .param(String.valueOf(an.id())).query(String.class).list())
                .containsExactly("STAFF_BUILDINGS_SET", "STAFF_SHIFTS_SET", "STAFF_SHIFTS_SET", "STAFF_WEEK_RESET");
    }
}
