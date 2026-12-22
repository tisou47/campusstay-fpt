package vn.edu.fpt.campusstay.roomcheck;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobReport;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.selfservice.SelfServiceTestBase;

import java.time.Duration;
import java.util.List;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Room-check tests on the operations fixtures; today is 09/12/2026. */
abstract class CheckTestBase extends SelfServiceTestBase {

    static final String SCHEDULES = "/admin/check-schedules";
    static final String RUNS = "/admin/check-runs";

    @Autowired JobRunner jobs;

    String body(String scope, String repeat, String startOn, int days) {
        return "{\"name\":\"Kiểm tra tòa A\",\"buildingId\":%d,\"scope\":\"%s\",\"repeat\":\"%s\",\"startOn\":\"%s\",\"days\":%d}"
                .formatted(buildingA, scope, repeat, startOn, days);
    }

    long schedule(String scope, String repeat, String startOn, int days) throws Exception {
        return id(call(manager, "POST", SCHEDULES, body(scope, repeat, startOn, days)).andExpect(status().isCreated()));
    }

    /** The clock at 10:00 {@code days} after today, then the jobs. */
    List<String> tickAfter(int days) {
        clock.set(NOW.plus(Duration.ofDays(days)));
        return jobs.tick(NOW, true).items().stream().filter(i -> i.job().equals("ROOM_CHECK")).map(JobReport.Item::summary).toList();
    }

    long livingIn(String code, long roomId, String bed) {
        long s = student(code, Gender.MALE);
        booking(s, bed(roomId, bed), fall, "CHECKED_IN");
        return s;
    }

    long notices(long studentId) {
        return count("SELECT count(*) FROM notifications WHERE student_id = ? AND title LIKE '%kiểm tra%'", studentId);
    }

    List<String> roomsOf(long runId) {
        return jdbc.sql("SELECT r.room_number FROM check_run_rooms c JOIN rooms r ON r.id = c.room_id WHERE c.run_id = ? ORDER BY 1")
                .param(runId).query(String.class).list();
    }

    long lastRun() {
        return count("SELECT max(id) FROM check_runs");
    }

    ResultActions schedules() throws Exception {
        return call(staff, "GET", SCHEDULES, null);
    }
}
