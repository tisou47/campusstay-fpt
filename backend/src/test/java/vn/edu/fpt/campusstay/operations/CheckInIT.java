package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec §4 and tests 1, 2 (photo count) and 14 (accountant): check-in. */
class CheckInIT extends OperationsTestBase {

    @Autowired TransactionTemplate tx;

    long student;
    long booking;

    @BeforeEach
    void assigned() {
        student = student("SE180001", Gender.MALE);
        booking = booking(student, bed(room(r4, "101", Gender.MALE), "B1"), spring, "ASSIGNED");
        clock.set(Instant.parse("2027-01-02T03:00:00Z")); // 2 days before the start: inside the 3-day window
    }

    @Autowired RolloverJob rollover;
    @Autowired List<vn.edu.fpt.campusstay.jobs.InstantJob> instantJobs;

    // R5: TC-173
    @Test
    void earlyCheckInOfSameBedRenewal_closesOldBooking() throws Exception {
        long an = student("SE180002", Gender.MALE);
        long bed = bed(room(r4, "102", Gender.MALE), "B1");
        long old = booking(an, bed, fall, "CHECKED_IN");
        long renewal = booking(an, bed, spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ? WHERE id = ?").params(old, renewal).update();

        checkIn(staff, renewal, allOk(), "[]").andExpect(status().isOk());
        assertThat(bookingStatus(old)).isEqualTo("CHECKED_OUT");
        assertThat(jdbc.sql("SELECT check_out_date FROM bookings WHERE id = ?").param(old).query(LocalDate.class).single())
                .isEqualTo(LocalDate.parse("2027-01-02"));
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'ROLLOVER_EARLY' AND target_id = ?", String.valueOf(old)))
                .isEqualTo(1);

        clock.set(Instant.parse("2027-01-05T03:00:00Z")); // past the old term's end and grace, on the new term's start
        instantJobs.stream().filter(j -> j.name().equals("OVERSTAY")).forEach(j -> j.run(clock.instant()));
        rollover.run(LocalDate.parse("2027-01-04"));
        assertThat(bookingStatus(old)).isEqualTo("CHECKED_OUT");
        assertThat(bookingStatus(renewal)).isEqualTo("CHECKED_IN");
        assertThat(count("SELECT count(*) FROM invoices WHERE student_id = ? AND kind = 'OVERSTAY'", an)).isZero();
    }

    String photo() throws Exception {
        return read(mvc.perform(multipart(API + "/admin/files")
                .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", FileIT.JPEG)).header("Authorization", staff))
                .andExpect(status().isCreated()), "$.id");
    }

    // R5: TC-167
    @Test
    void success_checkedInWithRecordAndPhotos() throws Exception {
        String p1 = photo();
        String p2 = photo();
        checkIn(staff, booking, items(Map.of("CURTAIN", "DAMAGED")), "[\"%s\",\"%s\"]".formatted(p1, p2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.checkInDate").value("2027-01-02"));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN");
        call(staff, "GET", "/admin/bookings/" + booking + "/inspections", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].kind").value("CHECK_IN"))
                .andExpect(jsonPath("$[0].photoIds", containsInAnyOrder(p1, p2)))
                .andExpect(jsonPath("$[0].items", hasSize(17)))
                .andExpect(jsonPath("$[0].items[?(@.code == 'CURTAIN')].condition").value("DAMAGED"))
                .andExpect(jsonPath("$[0].items[?(@.code == 'CURTAIN')].name").value("Rèm"))
                .andExpect(jsonPath("$[0].items[?(@.code == 'CURTAIN')].damagePrice").value(500000));
        // the manager checks in too
        long other = booking(student("SE180002", Gender.MALE), bed(room(r4, "102", Gender.MALE), "B1"), spring, "ASSIGNED");
        checkIn(manager, other, allOk(), null).andExpect(status().isOk());
    }

    // R5: TC-069
    @Test
    void missingItem_422WithTheList() throws Exception {
        String partial = jdbc.sql("SELECT code FROM inspection_items WHERE code NOT IN ('WARDROBE_KEY', 'CEILING_LIGHT')").query(String.class)
                .list().stream().map(c -> "{\"code\":\"%s\",\"condition\":\"OK\"}".formatted(c))
                .collect(Collectors.joining(",", "[", "]"));
        checkIn(staff, booking, partial, null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_ITEMS"))
                .andExpect(jsonPath("$.details.missing", containsInAnyOrder("WARDROBE_KEY", "CEILING_LIGHT")));
        checkIn(staff, booking, items(Map.of()).replace("\"CEILING_LIGHT\"", "\"NOPE\""), null)
                .andExpect(status().isUnprocessableContent());
        // an inactive item is no longer required
        jdbc.sql("UPDATE inspection_items SET active = FALSE WHERE code IN ('WARDROBE_KEY', 'CEILING_LIGHT')").update();
        checkIn(staff, booking, partial, null).andExpect(status().isOk());
    }

    // R5: TC-066
    @Test
    void tooEarly_422_andTheWindowIsASetting() throws Exception {
        clock.set(Instant.parse("2026-12-31T03:00:00Z")); // 4 days before
        checkIn(staff, booking, allOk(), null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TOO_EARLY"));
        setting(SettingKey.CHECKIN_EARLY_DAYS, "4");
        checkIn(staff, booking, allOk(), null).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT check_in_date FROM bookings WHERE id = ?").param(booking).query(LocalDate.class).single())
                .isEqualTo("2026-12-31");
    }

    // R5: TC-178
    @Test
    void noShow_409_checkedInTwice_409_accountant_403() throws Exception {
        checkIn(accountant, booking, allOk(), null).andExpect(status().isForbidden());
        checkIn(token(student), booking, allOk(), null).andExpect(status().isForbidden());
        checkIn(staff, booking, allOk(), null).andExpect(status().isOk());
        checkIn(staff, booking, allOk(), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        long other = booking(student("SE180002", Gender.MALE), bed(room(r4, "102", Gender.MALE), "B1"), spring, "NO_SHOW");
        checkIn(staff, other, allOk(), null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NO_SHOW"));
        checkIn(staff, 999_999, allOk(), null).andExpect(status().isNotFound());
    }

    // R5: TC-067
    @Test
    void elevenPhotos_422_andAPhotoOnAnotherRecord_422() throws Exception {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            ids.add("\"" + photo() + "\"");
        }
        checkIn(staff, booking, allOk(), ids.toString()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TOO_MANY_PHOTOS"));
        checkIn(staff, booking, allOk(), "[" + ids.getFirst() + "," + ids.getFirst() + "]")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
        checkIn(staff, booking, allOk(), "[\"00000000-0000-0000-0000-000000000000\"]")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
        checkIn(staff, booking, allOk(), "[" + ids.getFirst() + "]").andExpect(status().isOk());
        long other = booking(student("SE180002", Gender.MALE), bed(room(r4, "102", Gender.MALE), "B1"), spring, "ASSIGNED");
        checkIn(staff, other, allOk(), "[" + ids.getFirst() + "]").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
    }

    /** Two front-desk clerks press check-in on the same booking at once: one record, no 500. */
    @Test
    void twoClerksAtOnce_oneRecord_no500() throws Exception {
        String other = bearer(vn.edu.fpt.campusstay.auth.Role.DORM_STAFF);
        CountDownLatch locked = new CountDownLatch(1);
        // Hold the booking row so both requests are inside their transactions, waiting, when it is released.
        CompletableFuture<Void> holder = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            jdbc.sql("SELECT id FROM bookings WHERE id = ? FOR UPDATE").param(booking).query(Long.class).single();
            locked.countDown();
            sleep(1500);
        }));
        assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Integer> a = CompletableFuture.supplyAsync(() -> statusOf(staff));
        CompletableFuture<Integer> b = CompletableFuture.supplyAsync(() -> statusOf(other));
        holder.get(10, TimeUnit.SECONDS);
        List<Integer> statuses = List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(count("SELECT count(*) FROM inspection_records WHERE booking_id = ?", booking)).isEqualTo(1);
    }

    @Test
    void frontDesk_findsByCodeOrName_withRoomAndBed() throws Exception {
        long other = student("SE189999", Gender.FEMALE);
        booking(other, bed(room(r4, "201", Gender.FEMALE), "B2"), fall, "CHECKED_IN");
        booking(student("SE170000", Gender.MALE), bed(room(r4, "103", Gender.MALE), "B1"), spring, "CANCELLED");
        call(staff, "GET", "/admin/front-desk?q=se1800", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(booking))
                .andExpect(jsonPath("$[0].studentCode").value("SE180001"))
                .andExpect(jsonPath("$[0].roomNumber").value("101"))
                .andExpect(jsonPath("$[0].bedLabel").value("B1"))
                .andExpect(jsonPath("$[0].termName").value("SPRING2027"))
                .andExpect(jsonPath("$[0].status").value("ASSIGNED"));
        call(staff, "GET", "/admin/front-desk?q=viên SE18", null).andExpect(jsonPath("$", hasSize(2)));
        call(staff, "GET", "/admin/front-desk?q=SE17", null).andExpect(jsonPath("$", hasSize(0)));
    }

    /** After a term closes, students who never checked out must still be found so the desk can check them out. */
    @Test
    void frontDesk_closedTerm_findsCheckedInOnly() throws Exception {
        jdbc.sql("UPDATE academic_terms SET status = 'CLOSED' WHERE id = ?").param(fall).update();
        long stayed = booking(student("SE175555", Gender.MALE), bed(room(r4, "301", Gender.MALE), "B1"), fall, "CHECKED_IN");
        booking(student("SE175556", Gender.MALE), bed(room(r4, "302", Gender.MALE), "B1"), fall, "ASSIGNED");
        call(staff, "GET", "/admin/front-desk?q=SE1755", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(stayed));
    }

    private int statusOf(String token) {
        try {
            return checkIn(token, booking, allOk(), null).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
