package vn.edu.fpt.campusstay.operations;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** Slice 8 fixtures on top of {@link OperationsTestBase}. Months are written "2026-11". */
abstract class UtilityTestBase extends OperationsTestBase {

    static final String PERIODS = "/admin/utility-periods";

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

    void quota(long roomTypeId, double elecPerBed, double waterPerBed) {
        jdbc.sql("UPDATE room_types SET elec_quota_kwh_per_bed_month = ?, water_quota_m3_per_bed_month = ? WHERE id = ?")
                .params(elecPerBed, waterPerBed, roomTypeId).update();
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

    ResultActions preview(String token, long periodId) throws Exception {
        return call(token, "POST", PERIODS + "/" + periodId + "/preview", null);
    }

    ResultActions issue(String token, long periodId) throws Exception {
        return call(token, "POST", PERIODS + "/" + periodId + "/issue", null);
    }
}
