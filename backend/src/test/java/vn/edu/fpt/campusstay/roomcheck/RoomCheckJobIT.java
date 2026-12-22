package vn.edu.fpt.campusstay.roomcheck;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomCheckJobIT extends CheckTestBase {

    long lived;
    long empty;
    long a;

    @BeforeEach
    void rooms() {
        lived = room(r4, "101", Gender.MALE);
        empty = room(r4, "102", Gender.MALE);
        a = livingIn("SE410001", lived, "B1");
    }

    @Test
    void threeScopes() throws Exception {
        long pending = room(r4, "103", Gender.MALE);
        booking(student("SE410002", Gender.MALE), bed(pending, "B1"), fall, "CHECKOUT_PENDING");
        long over = room(r4, "104", Gender.MALE);
        booking(student("SE410003", Gender.MALE), bed(over, "B1"), fall, "OVERSTAY");
        long closed = room(r4, "105", Gender.MALE);
        jdbc.sql("UPDATE rooms SET status = 'INACTIVE' WHERE id = ?").param(closed).update();
        long other = room(r4, "201", Gender.MALE);
        jdbc.sql("UPDATE rooms SET building_id = (SELECT id FROM b) FROM (VALUES (1)) v WHERE rooms.id = ?"
                .replace("(SELECT id FROM b)", jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_B', 'Tòa B') RETURNING id")
                        .query(Long.class).single().toString())).param(other).update();
        long all = schedule("ALL", "ONCE", "2026-12-10", 3);
        long occupied = schedule("OCCUPIED", "ONCE", "2026-12-10", 3);
        long vacant = schedule("EMPTY", "ONCE", "2026-12-10", 3);
        tickAfter(1);
        assertThat(roomsOf(runOf(all))).containsExactly("101", "102", "103", "104");
        assertThat(roomsOf(runOf(occupied))).containsExactly("101", "104");
        assertThat(roomsOf(runOf(vacant))).containsExactly("102", "103");
    }

    long runOf(long schedule) {
        return count("SELECT id FROM check_runs WHERE schedule_id = ?", schedule);
    }

    @Test
    void noticeTheDayBefore() throws Exception {
        long next = livingIn("SE410004", empty, "B1");
        booking(student("SE410005", Gender.MALE), bed(lived, "B2"), spring, "ASSIGNED");
        schedule("ALL", "ONCE", "2026-12-12", 3);
        tickAfter(1);
        assertThat(count("SELECT count(*) FROM notifications")).isZero();
        assertThat(tickAfter(2)).containsExactly("2 sinh viên được báo trước về đợt kiểm phòng");
        jdbc.sql("UPDATE job_runs SET last_run_date = DATE '2026-12-10' WHERE job_name = 'ROOM_CHECK'").update();
        tickAfter(2);
        tickAfter(3);
        assertThat(count("SELECT count(*) FROM check_runs")).isEqualTo(1);
        assertThat(notices(a)).isEqualTo(1);
        assertThat(notices(next)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications")).isEqualTo(2);
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ?").param(a).query(String.class).single())
                .contains("DOM_A-101").contains("12/12/2026").contains("14/12/2026");
    }

    @Test
    void noNoticeWhenPausedOrEmpty() throws Exception {
        long id = schedule("ALL", "ONCE", "2026-12-12", 3);
        call(manager, "POST", SCHEDULES + "/" + id + "/pause", null).andExpect(status().isOk());
        schedule("EMPTY", "ONCE", "2026-12-12", 3);
        assertThat(tickAfter(2)).isEmpty();
        assertThat(count("SELECT count(*) FROM notifications")).isZero();
    }

    /** Today's jobs may have run already, so a schedule saved for tomorrow tells the students at once. */
    @Test
    void savedForTomorrow_toldAtOnce_once() throws Exception {
        tickAfter(0);
        long id = schedule("ALL", "WEEKLY", "2026-12-10", 3);
        assertThat(notices(a)).isEqualTo(1);
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "WEEKLY", "2026-12-10", 3)).andExpect(status().isOk());
        tickAfter(1);
        assertThat(notices(a)).isEqualTo(1);
    }

    /** Told nobody (empty rooms only), then the group is corrected the same day: the residents still hear of it. */
    @Test
    void groupCorrected_toldAgain() throws Exception {
        long id = schedule("EMPTY", "WEEKLY", "2026-12-10", 3);
        assertThat(notices(a)).isZero();
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "WEEKLY", "2026-12-10", 3)).andExpect(status().isOk());
        assertThat(notices(a)).isEqualTo(1);
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "WEEKLY", "2026-12-10", 5)).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ? ORDER BY id DESC LIMIT 1").param(a).query(String.class).single())
                .contains("14/12/2026");
    }

    /** Told of 10/12, but the run opens on 17/12: the students hear the real days. */
    @Test
    void openedLate_toldTheRealDays() throws Exception {
        schedule("ALL", "WEEKLY", "2026-12-10", 3);
        assertThat(notices(a)).isEqualTo(1);
        tickAfter(8);
        assertThat(notices(a)).isEqualTo(2);
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ? ORDER BY id DESC LIMIT 1").param(a).query(String.class).single())
                .contains("17/12/2026").contains("19/12/2026");
    }

    /** A one-off turn that finds the last run open waits for it instead of ending unseen. */
    @Test
    void onceWaitsForTheOpenRun() throws Exception {
        long id = schedule("ALL", "WEEKLY", "2026-12-10", 3);
        tickAfter(1);
        call(manager, "PUT", SCHEDULES + "/" + id, body("ALL", "ONCE", "2026-12-12", 3)).andExpect(status().isOk());
        assertThat(tickAfter(3)).containsExactly("Kiểm tra tòa A: đợt trước chưa gửi kết quả nên lùi lượt 12/12/2026");
        schedules().andExpect(jsonPath("$[0].status").value("ACTIVE"));
        jdbc.sql("UPDATE check_runs SET status = 'SUBMITTED'").update();
        tickAfter(4);
        assertThat(count("SELECT count(*) FROM check_runs")).isEqualTo(2);
        schedules().andExpect(jsonPath("$[0].status").value("DONE"));
    }

    @Test
    void opensOnTheDay() throws Exception {
        long id = schedule("ALL", "WEEKLY", "2026-12-12", 5);
        assertThat(tickAfter(3)).containsExactly("Mở đợt kiểm KP-000001 (Kiểm tra tòa A): 2 phòng");
        assertThat(jdbc.sql("SELECT starts_on || ' ' || due_on || ' ' || status FROM check_runs WHERE schedule_id = ?").param(id)
                .query(String.class).single()).isEqualTo("2026-12-12 2026-12-16 OPEN");
        schedules().andExpect(jsonPath("$[0].nextOn").value("2026-12-19")).andExpect(jsonPath("$[0].status").value("ACTIVE"));
        assertThat(notices(a)).as("nobody told the day before, so told now").isEqualTo(1);
    }

    @Test
    void noRoomNoRun() throws Exception {
        jdbc.sql("UPDATE rooms SET status = 'INACTIVE'").update();
        schedule("ALL", "ONCE", "2026-12-10", 3);
        assertThat(tickAfter(1)).containsExactly("Kiểm tra tòa A: không có phòng nào phù hợp nên không mở đợt");
        assertThat(count("SELECT count(*) FROM check_runs")).isZero();
        schedules().andExpect(jsonPath("$[0].status").value("DONE"));
    }

    @Test
    void skipsWhileTheLastIsOpen() throws Exception {
        schedule("ALL", "WEEKLY", "2026-12-10", 3);
        tickAfter(1);
        assertThat(tickAfter(7)).as("no notice for a run that will not open").isEmpty();
        assertThat(tickAfter(8)).containsExactly("Kiểm tra tòa A: đợt trước chưa gửi kết quả nên bỏ lượt 17/12/2026");
        assertThat(count("SELECT count(*) FROM check_runs")).isEqualTo(1);
        schedules().andExpect(jsonPath("$[0].nextOn").value("2026-12-24"));
        jdbc.sql("UPDATE check_runs SET status = 'SUBMITTED'").update();
        tickAfter(15);
        assertThat(count("SELECT count(*) FROM check_runs")).isEqualTo(2);
        assertThat(notices(a)).isEqualTo(2);
    }

    @Test
    void catchingUpOpensOnce() throws Exception {
        schedule("ALL", "WEEKLY", "2026-12-12", 5);
        tickAfter(0);
        assertThat(tickAfter(15)).containsExactly("Mở đợt kiểm KP-000001 (Kiểm tra tòa A): 2 phòng");
        assertThat(jdbc.sql("SELECT starts_on || ' ' || due_on FROM check_runs").query(String.class).list())
                .isEqualTo(List.of("2026-12-24 2026-12-28"));
        assertThat(notices(a)).isEqualTo(1);
        schedules().andExpect(jsonPath("$[0].nextOn").value("2026-12-26"));
    }

    @Test
    void termlyWaitsForTheNextTerm() throws Exception {
        jdbc.sql("DELETE FROM term_room_prices WHERE term_id = ?").param(spring).update();
        jdbc.sql("DELETE FROM academic_terms WHERE id = ?").param(spring).update();
        long id = schedule("ALL", "TERMLY", "2026-12-10", 3);
        tickAfter(1);
        schedules().andExpect(jsonPath("$[0].nextOn").isEmpty()).andExpect(jsonPath("$[0].status").value("ACTIVE"));
        call(manager, "POST", SCHEDULES + "/" + id + "/pause", null).andExpect(status().isOk());
        call(manager, "POST", SCHEDULES + "/" + id + "/resume", "{}").andExpect(status().isOk());
        term("SPRING", 2027, "OPEN", "2027-01-04", "2027-04-30");
        tickAfter(2);
        schedules().andExpect(jsonPath("$[0].nextOn").value("2027-04-08"));
    }
}
