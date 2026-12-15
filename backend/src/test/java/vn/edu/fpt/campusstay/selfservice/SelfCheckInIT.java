package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 5: the student checks in and sends the check-in record; 24-hour auto-accept. */
class SelfCheckInIT extends SelfServiceTestBase {

    @Autowired JobRunner jobs;

    long room;
    long a;
    long bookingA;

    void setUp(String status) {
        room = room(r4, "101", Gender.MALE);
        a = student("SE130001", Gender.MALE);
        bookingA = booking(a, bed(room, "B1"), fall, status);
    }

    String checkIn(long studentId, long bookingId) throws Exception {
        return call(token(studentId), "POST", "/me/bookings/" + bookingId + "/check-in", null).andReturn().getResponse()
                .getContentAsString();
    }

    @Test
    void checksIn() throws Exception {
        setUp("ASSIGNED");
        call(token(a), "POST", "/me/bookings/" + bookingA + "/check-in", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.checkInDate").value("2026-12-09"));
        assertThat(jdbc.sql("SELECT checkin_report_due_at FROM bookings WHERE id = ?").param(bookingA)
                .query(Timestamp.class).single().toInstant()).isEqualTo(NOW.plus(Duration.ofHours(24)));
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'DOOR_CODE' AND room_id = ?", room)).isEqualTo(1);
        long b = student("SE130002", Gender.MALE);
        long bookingB = booking(b, bed(room, "B2"), fall, "ASSIGNED");
        call(token(b), "POST", "/me/bookings/" + bookingB + "/check-in", null).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'DOOR_CODE' AND room_id = ?", room)).isEqualTo(1);
    }

    @Test
    void v1Rules() throws Exception {
        setUp("ASSIGNED");
        long other = student("SE130002", Gender.MALE);
        call(token(other), "POST", "/me/bookings/" + bookingA + "/check-in", null).andExpect(status().isNotFound());
        long early = booking(a, bed(room, "B2"), spring, "ASSIGNED");
        call(token(a), "POST", "/me/bookings/" + early + "/check-in", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TOO_EARLY"));
        jdbc.sql("UPDATE bookings SET status = 'NO_SHOW' WHERE id = ?").param(bookingA).update();
        call(token(a), "POST", "/me/bookings/" + bookingA + "/check-in", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_SHOW"));
        jdbc.sql("UPDATE bookings SET status = 'ASSIGNED' WHERE id = ?").param(bookingA).update();
        jdbc.sql("UPDATE academic_terms SET status = 'CLOSED' WHERE id = ?").param(fall).update();
        call(token(a), "POST", "/me/bookings/" + bookingA + "/check-in", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TERM_NOT_OPEN"));
    }

    // R5: TC-034
    @ParameterizedTest
    @ValueSource(strings = {"CHECKED_IN", "CHECKOUT_PENDING", "CHECKOUT_REVIEW", "OVERSTAY"})
    void bedStillOccupied(String previousStatus) throws Exception {
        room = room(r4, "101", Gender.MALE);
        long x = student("SE130009", Gender.MALE);
        long old = booking(x, bed(room, "B1"), fall, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET status = ? WHERE id = ?").params(previousStatus, old).update();
        a = student("SE130001", Gender.MALE);
        bookingA = booking(a, bed(room, "B1"), spring, "ASSIGNED");
        clock.set(Instant.parse("2027-01-02T03:00:00Z"));
        call(token(a), "POST", "/me/bookings/" + bookingA + "/check-in", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_STILL_OCCUPIED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Liên hệ nhân viên")));
        assertThat(bookingStatus(bookingA)).isEqualTo("ASSIGNED");
    }

    @Test
    void submitsRecord() throws Exception {
        setUp("CHECKED_IN");
        List<String> overview = photos(a, bookingA, "CHECK_IN", 2);
        String curtain = photo(a, bookingA, "CHECK_IN");
        String body = withKind(studentRecord(Map.of("CURTAIN", "DAMAGED"), Map.of("CURTAIN", curtain), overview), "CHECK_IN");
        call(token(a), "POST", "/me/bookings/" + bookingA + "/inspections", body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.submittedByRole").value("STUDENT"))
                .andExpect(jsonPath("$.itemPhotos.CURTAIN[0]").value(curtain))
                .andExpect(jsonPath("$.photoIds.length()").value(3));
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ?").param(bookingA)
                .query(String.class).single()).isEqualTo("STUDENT");
        call(token(a), "POST", "/me/bookings/" + bookingA + "/inspections", body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RECORD_ALREADY_SUBMITTED"));
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'INSPECTION_SUBMIT'")).isEqualTo(1);
    }

    // R5: TC-031
    @Test
    void recordRules() throws Exception {
        setUp("CHECKED_IN");
        String path = "/me/bookings/" + bookingA + "/inspections";
        List<String> overview = photos(a, bookingA, "CHECK_IN", 2);
        String curtain = photo(a, bookingA, "CHECK_IN");
        String noNote = withKind(studentRecord(Map.of("CURTAIN", "DAMAGED"), Map.of("CURTAIN", curtain), overview), "CHECK_IN")
                .replace(",\"note\":\"Hỏng/mất khi kiểm tra\"", "");
        call(token(a), "POST", path, noNote).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOTE_REQUIRED")).andExpect(jsonPath("$.details.code").value("CURTAIN"));
        call(token(a), "POST", path, withKind(studentRecord(Map.of("CURTAIN", "DAMAGED"), Map.of(), overview), "CHECK_IN"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PHOTO_REQUIRED"));
        call(token(a), "POST", path, withKind(studentRecord(Map.of(), Map.of(), overview.subList(0, 1)), "CHECK_IN"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOT_ENOUGH_OVERVIEW_PHOTOS"));
        // a photo taken for the check-out record, or for someone else's booking, or uploaded by staff
        String wrongKind = photo(a, bookingA, "CHECK_OUT");
        call(token(a), "POST", path, withKind(studentRecord(Map.of(), Map.of(), List.of(overview.getFirst(), wrongKind)), "CHECK_IN"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
        long b = student("SE130002", Gender.MALE);
        long bookingB = booking(b, bed(room, "B2"), fall, "CHECKED_IN");
        String othersPhoto = photo(b, bookingB, "CHECK_IN");
        call(token(a), "POST", path, withKind(studentRecord(Map.of(), Map.of(), List.of(overview.getFirst(), othersPhoto)), "CHECK_IN"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
        String staffPhoto = read(mvc.perform(multipart(API + "/admin/files")
                .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpeg(3))).header("Authorization", staff))
                .andExpect(status().isCreated()), "$.id");
        call(token(a), "POST", path, withKind(studentRecord(Map.of(), Map.of(), List.of(overview.getFirst(), staffPhoto)), "CHECK_IN"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
        assertThat(count("SELECT count(*) FROM inspection_records")).isZero();
    }

    /** Every item broken, each with its photo, plus {@code overview} overview photos. */
    private String allBroken(int overview) throws Exception {
        Map<String, String> conditions = new java.util.HashMap<>();
        Map<String, String> itemPhotos = new java.util.HashMap<>();
        for (String code : jdbc.sql("SELECT code FROM inspection_items WHERE active").query(String.class).list()) {
            conditions.put(code, "DAMAGED");
            itemPhotos.put(code, photo(a, bookingA, "CHECK_IN"));
        }
        return withKind(studentRecord(conditions, itemPhotos, photos(a, bookingA, "CHECK_IN", overview)), "CHECK_IN");
    }

    @Test
    void allSeventeenItemsDamaged_accepted() throws Exception {
        setUp("CHECKED_IN");
        call(token(a), "POST", "/me/bookings/" + bookingA + "/inspections", allBroken(2)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.photoIds.length()").value(19));
    }

    // R5: TC-032
    @Test
    void twentySixPhotos_rejected() throws Exception {
        setUp("CHECKED_IN");
        call(token(a), "POST", "/me/bookings/" + bookingA + "/inspections", allBroken(9))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TOO_MANY_PHOTOS"))
                .andExpect(jsonPath("$.message").value("Mỗi biên bản tối đa 25 ảnh"));
        call(token(a), "POST", "/me/bookings/" + bookingA + "/inspections", allBroken(8)).andExpect(status().isCreated());
    }

    @Test
    void autoAccept() throws Exception {
        setUp("ASSIGNED");
        call(token(a), "POST", "/me/bookings/" + bookingA + "/check-in", null).andExpect(status().isOk());
        long b = student("SE130002", Gender.MALE);
        long bookingB = booking(b, bed(room, "B2"), fall, "ASSIGNED");
        call(token(b), "POST", "/me/bookings/" + bookingB + "/check-in", null).andExpect(status().isOk());
        call(token(b), "POST", "/me/bookings/" + bookingB + "/inspections",
                withKind(studentRecord(Map.of(), Map.of(), photos(b, bookingB, "CHECK_IN", 2)), "CHECK_IN"))
                .andExpect(status().isCreated());

        clock.set(NOW.plus(Duration.ofHours(24)).plusSeconds(60));
        jobs.tick(clock.instant(), true);
        Map<String, Object> rec = jdbc.sql("""
                        SELECT submitted_by_role, auto_accepted, note, jsonb_array_length(items) AS n,
                               (SELECT count(*) FROM jsonb_array_elements(items) e WHERE e->>'condition' <> 'OK') AS not_ok
                        FROM inspection_records WHERE booking_id = ?""").param(bookingA).query().singleRow();
        assertThat(rec).containsEntry("submitted_by_role", "AUTO").containsEntry("auto_accepted", true)
                .containsEntry("note", "Tự chốt sau 24 giờ").containsEntry("n", 17).containsEntry("not_ok", 0L);
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'INSPECTION_AUTO'")).isEqualTo(1);
        jobs.tick(clock.instant(), true);
        assertThat(count("SELECT count(*) FROM inspection_records")).isEqualTo(2);
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ?").param(bookingB)
                .query(String.class).single()).isEqualTo("STUDENT");
    }

    @Test
    void staffCheckInIsStaff() throws Exception {
        setUp("ASSIGNED");
        checkIn(staff, bookingA, allOk(), null).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ?").param(bookingA)
                .query(String.class).single()).isEqualTo("STAFF");
        assertThat(jdbc.sql("SELECT check_in_date FROM bookings WHERE id = ?").param(bookingA).query(LocalDate.class).single())
                .isEqualTo("2026-12-09");
    }

    @Test
    void noOtherRecords() throws Exception {
        setUp("CHECKED_IN");
        long b = student("SE130002", Gender.MALE);
        long bookingB = booking(b, bed(room, "B2"), fall, "CHECKED_IN");
        List<String> photosB = photos(b, bookingB, "CHECK_IN", 2);
        call(token(b), "POST", "/me/bookings/" + bookingB + "/inspections",
                withKind(studentRecord(Map.of(), Map.of(), photosB), "CHECK_IN")).andExpect(status().isCreated());
        call(token(a), "GET", "/me/bookings/" + bookingB + "/inspections", null).andExpect(status().isNotFound());
        call(token(a), "GET", "/files/" + photosB.getFirst(), null).andExpect(status().isNotFound());
        call(token(b), "GET", "/me/bookings/" + bookingB + "/inspections", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        call(token(b), "GET", "/files/" + photosB.getFirst(), null).andExpect(status().isOk());
    }
}
