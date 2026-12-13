package vn.edu.fpt.campusstay.operations;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** Slice 8 fixtures on top of {@link OperationsTestBase}. Months are written "2026-11". */
abstract class UtilityTestBase extends OperationsTestBase {

    static final String PERIODS = "/admin/utility-periods";
    static final String RUNS = "/admin/utility-runs";

    long period(String month, String status) {
        return jdbc.sql("INSERT INTO utility_periods (month, status, created_at) VALUES (?, ?, now()) RETURNING id")
                .params(LocalDate.parse(month + "-01"), status).query(Long.class).single();
    }

    void reading(long periodId, long roomId, double elecPrev, double elecCurr, double waterPrev, double waterCurr) {
        jdbc.sql("""
                        INSERT INTO meter_readings (period_id, room_id, elec_prev, elec_curr, water_prev, water_curr, entered_at)
                        VALUES (?, ?, ?, ?, ?, ?, now())""")
                .params(periodId, roomId, elecPrev, elecCurr, waterPrev, waterCurr).update();
    }

    void termQuota(long roomTypeId, double elec, double water) {
        jdbc.sql("UPDATE room_types SET elec_quota_kwh_per_room_term = ?, water_quota_m3_per_room_term = ? WHERE id = ?")
                .params(elec, water, roomTypeId).update();
    }

    /** The month's period (opened OPEN when missing). */
    long periodOf(String month) {
        return jdbc.sql("SELECT id FROM utility_periods WHERE month = ?").param(LocalDate.parse(month + "-01")).query(Long.class)
                .optional().orElseGet(() -> period(month, "OPEN"));
    }

    /** Consecutive monthly readings from {@code fromMonth}: each month starts where the previous one ended. */
    void readings(long roomId, String fromMonth, double elecStart, double[] elecUsed, double waterStart, double[] waterUsed) {
        java.time.YearMonth m = java.time.YearMonth.parse(fromMonth);
        double e = elecStart;
        double w = waterStart;
        for (int i = 0; i < elecUsed.length; i++, m = m.plusMonths(1)) {
            reading(periodOf(m.toString()), roomId, e, e + elecUsed[i], w, w + waterUsed[i]);
            e += elecUsed[i];
            w += waterUsed[i];
        }
    }

    long run(long termId) {
        return jdbc.sql("INSERT INTO utility_runs (term_id, status, created_at) VALUES (?, 'OPEN', now()) RETURNING id")
                .param(termId).query(Long.class).single();
    }

    /** A booking CHECKED_IN on {@code in} (and CHECKED_OUT on {@code out} when given), straight in SQL. */
    long stay(long studentId, long bedId, long termId, String in, String out) {
        return jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date, check_out_date)
                        VALUES (?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(studentId, bedId, termId, out == null ? "CHECKED_IN" : "CHECKED_OUT", LocalDate.parse(in),
                        out == null ? null : LocalDate.parse(out))
                .query(Long.class).single();
    }

    ResultActions open(String token, String month) throws Exception {
        return call(token, "POST", PERIODS, "{\"month\":\"" + month + "-01\"}");
    }

    ResultActions save(String token, long periodId, long roomId, String json) throws Exception {
        return call(token, "PUT", PERIODS + "/" + periodId + "/readings/" + roomId, json);
    }

    ResultActions csv(String token, long periodId, String content) throws Exception {
        return mvc.perform(multipart(API + PERIODS + "/" + periodId + "/readings/import")
                .file(new MockMultipartFile("file", "readings.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8)))
                .header("Authorization", token));
    }

    ResultActions openRun(String token, long termId) throws Exception {
        return call(token, "POST", RUNS, "{\"termId\":" + termId + "}");
    }

    ResultActions preview(String token, long runId) throws Exception {
        return call(token, "POST", RUNS + "/" + runId + "/preview", null);
    }

    ResultActions issue(String token, long runId) throws Exception {
        return call(token, "POST", RUNS + "/" + runId + "/issue", null);
    }
}
