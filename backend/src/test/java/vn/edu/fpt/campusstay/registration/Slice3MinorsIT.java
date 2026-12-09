package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 5 §6.3: the two slice-3 minors (leader hand-over, cancelling a lapsed hold → test 13). */
class Slice3MinorsIT extends RegistrationTestBase {

    @org.springframework.beans.factory.annotation.Autowired vn.edu.fpt.campusstay.jobs.JobRunner runner;

    long r4;

    @BeforeEach
    void types() {
        r4 = roomType("R4", 4);
        room(buildingA, r4, "103", Gender.MALE);
        price(spring, r4, 2_000_000);
    }

    long apply(String token, String group) throws Exception {
        return id(call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"group":%s}""".formatted(r4, group)).andExpect(status().isCreated()));
    }

    void lapse(long applicationId) {
        jdbc.sql("UPDATE room_applications SET hold_expires_at = ? WHERE id = ?").params(ts(NOW.minusSeconds(60)), applicationId)
                .update();
    }

    long leader(long applicationId) {
        return jdbc.sql("SELECT g.leader_student_id FROM roommate_groups g JOIN room_applications a ON a.group_id = g.id WHERE a.id = ?")
                .param(applicationId).query(Long.class).single();
    }

    @Test
    void leaderLeaves_skipsLapsedMember_handsToLiveOne() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long binhId = student("SE180003", Gender.MALE);
        long cuongId = student("SE180005", Gender.MALE);
        long a = apply(an, "{\"create\":true}");
        String code = read(call(an, "GET", "/me/applications", null), "$[0].group.code");
        long b = apply(token(binhId), "{\"code\":\"" + code + "\"}");
        clock.set(NOW.plusSeconds(1)); // C joins after B
        long c = apply(token(cuongId), "{\"code\":\"" + code + "\"}");
        lapse(b);

        call(an, "DELETE", "/me/applications/" + a + "/group", null).andExpect(status().isOk());

        assertThat(leader(c)).isEqualTo(cuongId);
    }

    @Test
    void leaderLeaves_onlyLapsedLeft_groupDeleted() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long a = apply(an, "{\"create\":true}");
        String code = read(call(an, "GET", "/me/applications", null), "$[0].group.code");
        long b = apply(token(student("SE180003", Gender.MALE)), "{\"code\":\"" + code + "\"}");
        lapse(b);

        call(an, "DELETE", "/me/applications/" + a + "/group", null).andExpect(status().isOk());
        runner.tick(clock.instant(), false); // the expiry job unlinks the lapsed member, the last one out deletes the group

        assertThat(jdbc.sql("SELECT count(*) FROM roommate_groups").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT group_id FROM room_applications WHERE id = ?").param(b).query(Long.class).optional()).isEmpty();
        assertThat(jdbc.sql("SELECT status FROM room_applications WHERE id = ?").param(b).query(String.class).single()).isEqualTo("EXPIRED");
    }

    @Test
    void cancel_lapsedHold_409HoldExpired_byStudentAndManager() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long a = apply(an, "null");
        clock.set(NOW.plus(DAY).plusSeconds(3600));

        call(an, "POST", "/me/applications/" + a + "/cancel", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HOLD_EXPIRED"));
        call(manager, "POST", "/admin/applications/" + a + "/cancel", "{\"reason\":\"Quá hạn\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HOLD_EXPIRED"));
        assertThat(jdbc.sql("SELECT status FROM room_applications WHERE id = ?").param(a).query(String.class).single())
                .isEqualTo("PENDING_PAYMENT");
    }
}
