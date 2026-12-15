package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.CountingDailyJob;
import vn.edu.fpt.campusstay.jobs.JobReport;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec slice 5 §7 tests 5, 6 and 8: daily jobs catch up day by day. FALL_2026 (ACTIVE) ends 2026-12-31, SPRING_2027
 * (OPEN) runs 2027-01-04 → 2027-04-30.
 */
class DailyJobIT extends RegistrationTestBase {

    static final Instant JAN_1 = Instant.parse("2027-01-01T03:00:00Z"); // 10:00 in Vietnam

    @Autowired JobRunner runner;
    @Autowired CountingDailyJob counter;

    @BeforeEach
    void start() {
        counter.reset();
        clock.set(JAN_1);
    }

    JobReport tick() {
        return runner.tick(clock.instant(), false);
    }

    void advanceDays(int days) {
        clock.set(clock.instant().plus(DAY.multipliedBy(days)));
    }

    String termStatus(long id) {
        return jdbc.sql("SELECT status FROM academic_terms WHERE id = ?").param(id).query(String.class).single();
    }

    LocalDate lastRun(String job) {
        return jdbc.sql("SELECT last_run_date FROM job_runs WHERE job_name = ?").param(job).query(LocalDate.class).single();
    }

    static List<JobReport.Item> termItems(JobReport r) {
        return r.items().stream().filter(i -> i.job().equals("TERM_STATUS")).toList();
    }

    static Map<LocalDate, Integer> days(String from, String to) {
        return LocalDate.parse(from).datesUntil(LocalDate.parse(to).plusDays(1))
                .collect(Collectors.toMap(d -> d, d -> 1));
    }

    @Test
    void noRow_startsToday_noBackfill() {
        JobReport r = tick();

        assertThat(counter.runs).isEqualTo(days("2027-01-01", "2027-01-01"));
        assertThat(termItems(r)).extracting(JobReport.Item::date).containsExactly(LocalDate.parse("2027-01-01"));
        assertThat(termStatus(fall)).isEqualTo("CLOSED");
        assertThat(lastRun("TERM_STATUS")).isEqualTo(LocalDate.parse("2027-01-01"));
    }

    // R5: TC-146
    @Test
    void advance10Days_acrossStart_activeOnStartDay() {
        tick();
        advanceDays(10);

        JobReport r = tick();

        assertThat(termItems(r)).extracting(JobReport.Item::date, JobReport.Item::summary)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(LocalDate.parse("2027-01-04"),
                        "Kỳ SPRING2027 bắt đầu, chuyển sang ACTIVE"));
        assertThat(termStatus(spring)).isEqualTo("ACTIVE");
        assertThat(lastRun("TERM_STATUS")).isEqualTo(LocalDate.parse("2027-01-11"));
        assertThat(lastRun("TEST_COUNTER")).isEqualTo(LocalDate.parse("2027-01-11"));
        assertThat(counter.runs).isEqualTo(days("2027-01-01", "2027-01-11"));
    }

    @Test
    void activeWithPaidWaiting_warns() {
        long type = roomType("R2", 2);
        application(student("SE180001", vn.edu.fpt.campusstay.common.Gender.MALE), spring, type, null, "PAID_WAITING_ALLOCATION");
        tick();
        advanceDays(3);

        assertThat(termItems(tick())).extracting(JobReport.Item::summary).containsExactly(
                "Kỳ SPRING2027 bắt đầu, chuyển sang ACTIVE",
                "Kỳ SPRING2027: còn 1 đơn đã trả tiền chưa được xếp phòng");
    }

    @Test
    void draftPastRenewalOpen_warnsOnThatDay() {
        long summer = term("SUMMER", 2027, "DRAFT", LocalDate.parse("2027-05-10"), LocalDate.parse("2027-08-20"),
                Instant.parse("2027-01-05T01:00:00Z"), null, null, null);
        tick();
        advanceDays(10);

        assertThat(termItems(tick())).extracting(JobReport.Item::date, JobReport.Item::summary).contains(
                org.assertj.core.groups.Tuple.tuple(LocalDate.parse("2027-01-05"),
                        "Kỳ SUMMER2027 đã tới ngày mở gia hạn nhưng chưa mở"));
        assertThat(termStatus(summer)).isEqualTo("DRAFT");
    }

    // R5: TC-137, TC-147
    @Test
    void advance200Days_openActiveClosedInOrder() {
        tick();
        advanceDays(200);

        JobReport r = tick();

        assertThat(termItems(r)).extracting(JobReport.Item::date, JobReport.Item::summary).containsExactly(
                org.assertj.core.groups.Tuple.tuple(LocalDate.parse("2027-01-04"), "Kỳ SPRING2027 bắt đầu, chuyển sang ACTIVE"),
                org.assertj.core.groups.Tuple.tuple(LocalDate.parse("2027-05-01"), "Kỳ SPRING2027 kết thúc, chuyển sang CLOSED"));
        assertThat(termStatus(spring)).isEqualTo("CLOSED");
    }

    // R5: TC-135
    @Test
    void failOnDay3_lastRunStopsAtDay2_nextTickResumes() {
        tick(); // 2027-01-01
        advanceDays(5); // days 1..5 = 01-02 .. 01-06
        counter.failOn(LocalDate.parse("2027-01-04"));

        tick();

        assertThat(lastRun("TEST_COUNTER")).isEqualTo(LocalDate.parse("2027-01-03"));
        assertThat(lastRun("TERM_STATUS")).isEqualTo(LocalDate.parse("2027-01-06")); // other jobs carry on

        counter.failOn(null);
        tick();

        assertThat(lastRun("TEST_COUNTER")).isEqualTo(LocalDate.parse("2027-01-06"));
        assertThat(counter.runs).isEqualTo(days("2027-01-01", "2027-01-06"));
    }
}
