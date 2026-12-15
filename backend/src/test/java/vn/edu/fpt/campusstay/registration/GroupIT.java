package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec test 9 and the group half of test 12. */
class GroupIT extends RegistrationTestBase {

    long r2;
    long r4;

    /** R2 (two male rooms = 4 slots) and R4 (one male room = 4 slots), both priced. */
    void setUpTypes() {
        r2 = roomType("R2", 2);
        r4 = roomType("R4", 4);
        room(buildingA, r2, "101", Gender.MALE);
        room(buildingA, r2, "102", Gender.MALE);
        room(buildingA, r4, "103", Gender.MALE);
        room(buildingA, r4, "201", Gender.FEMALE);
        price(spring, r2, 1_500_000);
        price(spring, r4, 2_000_000);
    }

    String createGroup(String token, long roomTypeId) throws Exception {
        return read(call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"group":{"create":true}}""".formatted(roomTypeId))
                .andExpect(status().isCreated()), "$.group.code");
    }

    org.springframework.test.web.servlet.ResultActions join(String token, long roomTypeId, String code) throws Exception {
        return call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"group":{"code":"%s"}}""".formatted(roomTypeId, code));
    }

    // R5: TC-016
    @Test
    void createThenJoinByCode_membersSeeEachOther() throws Exception {
        setUpTypes();
        String an = token(student("SE180001", Gender.MALE));
        String binh = token(student("SE180003", Gender.MALE));

        String code = createGroup(an, r4);
        assertThat(code).matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}");
        join(binh, r4, " " + code.toLowerCase() + " ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.group.code").value(code))
                .andExpect(jsonPath("$.group.leader").value(false));

        call(an, "GET", "/me/applications", null)
                .andExpect(jsonPath("$[0].group.leader").value(true))
                .andExpect(jsonPath("$[0].group.members[*].studentCode").value(containsInAnyOrder("SE180001", "SE180003")))
                .andExpect(jsonPath("$[0].group.members[*].fullName").value(containsInAnyOrder("Sinh viên SE180001", "Sinh viên SE180003")))
                .andExpect(jsonPath("$[0].group.members[*].status").value(containsInAnyOrder("PENDING_PAYMENT", "PENDING_PAYMENT")));
    }

    @Test
    void groupOfOtherTypeOrGender_isMismatch() throws Exception {
        setUpTypes();
        String code = createGroup(token(student("SE180001", Gender.MALE)), r4);

        join(token(student("SE180003", Gender.MALE)), r2, code)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("GROUP_MISMATCH"));
        join(token(student("SE180002", Gender.FEMALE)), r4, code)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("GROUP_MISMATCH"));
        assertThat(jdbc.sql("SELECT count(*) FROM room_applications").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void groupLargerThanRoomType_isFull() throws Exception {
        setUpTypes();
        String code = createGroup(token(student("SE180001", Gender.MALE)), r2);
        join(token(student("SE180003", Gender.MALE)), r2, code).andExpect(status().isCreated());

        join(token(student("SE180005", Gender.MALE)), r2, code)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GROUP_FULL"));
    }

    @Test
    void twoStudents_raceForLastSeat_onlyOneGetsIt() throws Exception {
        setUpTypes();
        String code = createGroup(token(student("SE180001", Gender.MALE)), r2);
        String binh = token(student("SE180003", Gender.MALE));
        String cuong = token(student("SE180005", Gender.MALE));

        List<MvcResult> results = ConcurrencyIT.race(List.<Callable<MvcResult>>of(
                () -> join(binh, r2, code).andReturn(), () -> join(cuong, r2, code).andReturn()));

        assertThat(ConcurrencyIT.countStatus(results, 201)).isEqualTo(1);
        assertThat(ConcurrencyIT.codes(results, 409)).containsExactly("GROUP_FULL");
    }

    @Test
    void leaderCancels_leadershipGoesToEarliestMember_lastOneOutDeletesGroup() throws Exception {
        setUpTypes();
        String an = token(student("SE180001", Gender.MALE));
        String binh = token(student("SE180003", Gender.MALE));
        String cuong = token(student("SE180005", Gender.MALE));
        String code = createGroup(an, r4);
        clock.set(NOW.plus(Duration.ofMinutes(1)));
        long binhApp = id(join(binh, r4, code).andExpect(status().isCreated()));
        clock.set(NOW.plus(Duration.ofMinutes(2)));
        long cuongApp = id(join(cuong, r4, code).andExpect(status().isCreated()));
        long anApp = jdbc.sql("SELECT id FROM room_applications WHERE group_id IS NOT NULL ORDER BY id LIMIT 1")
                .query(Long.class).single();

        call(an, "POST", "/me/applications/" + anApp + "/cancel", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.group").doesNotExist());
        call(binh, "GET", "/me/applications", null)
                .andExpect(jsonPath("$[0].group.leader").value(true))
                .andExpect(jsonPath("$[0].group.members.length()").value(2));

        call(binh, "POST", "/me/applications/" + binhApp + "/cancel", null).andExpect(status().isOk());
        call(cuong, "POST", "/me/applications/" + cuongApp + "/cancel", null).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT count(*) FROM roommate_groups").query(Long.class).single()).isZero();
    }

    @Test
    void joinAndLeaveAfterApplying() throws Exception {
        setUpTypes();
        String an = token(student("SE180001", Gender.MALE));
        String binh = token(student("SE180003", Gender.MALE));
        long anApp = id(applyNew(an, r4));
        long binhApp = id(applyNew(binh, r4));

        String code = read(call(an, "POST", "/me/applications/" + anApp + "/group", "{\"create\":true}")
                .andExpect(status().isOk()), "$.group.code");
        call(an, "POST", "/me/applications/" + anApp + "/group", "{\"create\":true}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_IN_GROUP"));
        call(binh, "POST", "/me/applications/" + binhApp + "/group", "{\"code\":\"%s\"}".formatted(code))
                .andExpect(status().isOk()).andExpect(jsonPath("$.group.members.length()").value(2));

        call(binh, "DELETE", "/me/applications/" + binhApp + "/group", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.group").doesNotExist());
        call(an, "GET", "/me/applications", null).andExpect(jsonPath("$[0].group.members.length()").value(1));
    }

    @Test
    void wrongCodes_areLimitedPerStudent() throws Exception {
        setUpTypes();
        String code = createGroup(token(student("SE180001", Gender.MALE)), r4);
        String guesser = token(student("SE180003", Gender.MALE));

        for (int i = 0; i < 10; i++) {
            join(guesser, r4, "ZZZZZ" + i).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("GROUP_NOT_FOUND"));
        }
        join(guesser, r4, code).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        assertThat(jdbc.sql("SELECT count(*) FROM room_applications").query(Long.class).single()).isEqualTo(1);
        join(token(student("SE180005", Gender.MALE)), r4, code).andExpect(status().isCreated());
    }

    @Test
    void outsiders_cannotSeeOrTouchTheGroup() throws Exception {
        setUpTypes();
        String an = token(student("SE180001", Gender.MALE));
        createGroup(an, r4);
        long anApp = jdbc.sql("SELECT id FROM room_applications").query(Long.class).single();
        String outsider = token(student("SE180003", Gender.MALE));
        long outsiderApp = id(applyNew(outsider, r4));

        String mine = call(outsider, "GET", "/me/applications", null).andReturn().getResponse().getContentAsString();
        String reg = call(outsider, "GET", "/me/registration", null).andReturn().getResponse().getContentAsString();
        assertThat(mine + reg).doesNotContain("SE180001");
        call(outsider, "POST", "/me/applications/" + anApp + "/group", "{\"create\":true}").andExpect(status().isNotFound());
        call(outsider, "DELETE", "/me/applications/" + anApp + "/group", null).andExpect(status().isNotFound());
        call(outsider, "DELETE", "/me/applications/" + outsiderApp + "/group", null)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_IN_GROUP"));
    }
}
