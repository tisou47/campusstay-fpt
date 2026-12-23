package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.registration.ConcurrencyIT;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 13 spec 6.3–6.5: staff review, the statement, settlement once on accept or timeout, staff check-out, transfer. */
class CheckoutReviewIT extends SelfServiceTestBase {

    static final Instant DEC_11 = Instant.parse("2026-12-11T03:00:00Z");

    @Autowired JobRunner jobs;

    long room;
    long a;
    long booking;

    @BeforeEach
    void checkedIn() {
        room = room(r4, "101", Gender.MALE);
        a = student("SE130001", Gender.MALE);
        booking = booking(a, bed(room, "B1"), fall, "CHECKED_IN");
        heldDeposit(a);
        checkInRecord(booking);
    }

    /** Lát 26 dòng 67: every item the clerk turns DAMAGED/MISSING against the student's record needs its own photo. */
    @Test
    void twoStaffAddedDamages_needPhotoEach() throws Exception {
        selfCheckOut();
        String p1 = staffPhoto();
        String p2 = staffPhoto();
        String items = items(Map.of("CEILING_LIGHT", "MISSING", "DESK", "DAMAGED"));
        String url = "/admin/bookings/" + booking + "/checkout-review";
        call(staff, "POST", url, "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"itemPhotoIds\":{\"CEILING_LIGHT\":[\"%s\"]}}"
                .formatted(items, p1))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PHOTO_REQUIRED"))
                .andExpect(jsonPath("$.details.code").value("DESK"));
        call(staff, "POST", url, "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"itemPhotoIds\":{\"CEILING_LIGHT\":[\"%s\"],\"DESK\":[\"%s\"]}}"
                .formatted(items, p1, p2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.review.itemPhotos.DESK[0]").value(p2))
                .andExpect(jsonPath("$.review.itemPhotos.CEILING_LIGHT[0]").value(p1));
    }

    /** Review finding: item photos have their own limit (3 each), not the 10 general photos' limit. */
    @Test
    void itemPhotosDoNotCountAgainstTheTenGeneralPhotos() throws Exception {
        selfCheckOut();
        List<String> general = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            general.add("\"" + staffPhoto() + "\"");
        }
        String l1 = staffPhoto(), l2 = staffPhoto(), d1 = staffPhoto(), d2 = staffPhoto();
        String items = items(Map.of("CEILING_LIGHT", "MISSING", "DESK", "DAMAGED"));
        String url = "/admin/bookings/" + booking + "/checkout-review";
        String tooMany = "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"itemPhotoIds\":{\"CEILING_LIGHT\":[\"%s\",\"%s\",\"%s\",\"%s\"],\"DESK\":[\"%s\"]}}"
                .formatted(items, l1, l2, d1, d2, staffPhoto());
        call(staff, "POST", url, tooMany).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TOO_MANY_PHOTOS"));
        call(staff, "POST", url, "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[%s],\"itemPhotoIds\":{\"CEILING_LIGHT\":[\"%s\",\"%s\"],\"DESK\":[\"%s\",\"%s\"]}}"
                .formatted(items, String.join(",", general), l1, l2, d1, d2)).andExpect(status().isOk());
    }

    @Test
    void damageTheStudentAlreadyReported_needsNoStaffPhoto() throws Exception {
        clock.set(DEC_11);
        String own = photos(a, booking, "CHECK_OUT", 1).get(0);
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out",
                studentRecord(Map.of("DESK", "DAMAGED"), Map.of("DESK", own), photos(a, booking, "CHECK_OUT", 2))).andExpect(status().isOk());
        confirm(review(Map.of("DESK", "DAMAGED"), List.of(), null));
    }

    void selfCheckOut() throws Exception {
        clock.set(DEC_11);
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, booking, "CHECK_OUT", 2))).andExpect(status().isOk());
    }

    String staffPhoto() throws Exception {
        return read(mvc.perform(multipart(API + "/admin/files")
                .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpeg(7))).header("Authorization", staff))
                .andExpect(status().isCreated()), "$.id");
    }

    String review(Map<String, String> conditions, List<String> photoIds, String extra) {
        String photos = photoIds.stream().map(p -> "\"" + p + "\"").collect(java.util.stream.Collectors.joining(",", "[", "]"));
        // The photos are of the (one) damaged item: each damage the clerk adds needs its own photo (lát 26 dòng 67).
        String damaged = conditions.keySet().stream().findFirst().orElse(null);
        String itemPhotos = damaged == null || photoIds.isEmpty() ? "{}" : "{\"" + damaged + "\":" + photos + "}";
        return "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"itemPhotoIds\":%s%s}"
                .formatted(items(conditions), itemPhotos, extra == null ? "" : "," + extra);
    }

    void confirm(String body) throws Exception {
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review", body).andExpect(status().isOk());
    }

    String depositStatus() {
        return jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(a).query(String.class).single();
    }

    // R5: TC-176
    @Test
    void confirmProducesStatement() throws Exception {
        selfCheckOut();
        call(manager, "GET", "/admin/bookings/" + booking + "/checkout-review", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CHECKOUT_PENDING"))
                .andExpect(jsonPath("$.checkIn.kind").value("CHECK_IN"))
                .andExpect(jsonPath("$.checkOut.submittedByRole").value("STUDENT"))
                .andExpect(jsonPath("$.review").doesNotExist());
        String photo = staffPhoto();
        String body = review(Map.of("CEILING_LIGHT", "DAMAGED"), List.of(photo), null);
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review/preview", body).andExpect(status().isOk())
                .andExpect(jsonPath("$.damageAmount").value(300000)).andExpect(jsonPath("$.refundAmount").value(0));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKOUT_PENDING");
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review", body).andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CHECKOUT_REVIEW"))
                .andExpect(jsonPath("$.review.statement.depositAmount").value(0))
                .andExpect(jsonPath("$.review.statement.damageAmount").value(300000))
                .andExpect(jsonPath("$.review.statement.refundAmount").value(0))
                .andExpect(jsonPath("$.review.photoIds[0]").value(photo));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKOUT_REVIEW");
        assertThat(jdbc.sql("SELECT review_due_at FROM bookings WHERE id = ?").param(booking).query(Timestamp.class).single()
                .toInstant()).isEqualTo(DEC_11.plus(Duration.ofHours(72)));
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Bảng kê trả phòng đã sẵn sàng'", a))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isZero();
        assertThat(depositStatus()).isEqualTo("HELD");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'CHECKOUT_REVIEW_CONFIRM'")).isEqualTo(1);
        call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CHECKOUT_REVIEW"))
                .andExpect(jsonPath("$.statement.refundAmount").value(0))
                .andExpect(jsonPath("$.finalSettlement").doesNotExist());
        // the ROOM_CHECK closes once the door code is changed too
        assertThat(jdbc.sql("SELECT status FROM staff_tasks WHERE type = 'ROOM_CHECK' AND booking_id = ?").param(booking)
                .query(String.class).single()).isEqualTo("OPEN");
        call(staff, "PUT", "/admin/rooms/" + room + "/door-code", "{\"code\":\"4321\"}").andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT status FROM staff_tasks WHERE type = 'ROOM_CHECK' AND booking_id = ?").param(booking)
                .query(String.class).single()).isEqualTo("DONE");
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review", body).andExpect(status().isConflict());
    }

    /** Slice 17 (BA 9.2 A): the leaver sees what they are charged for and the staff photo of it; nobody else does. */
    @Test
    void leaverSeesItemsAndPhotosStaffAdded() throws Exception {
        long roommate = student("SE130002", Gender.MALE);
        booking(roommate, bed(room, "B2"), fall, "CHECKED_IN");
        String settlement = "/me/bookings/" + booking + "/settlement";
        selfCheckOut();
        call(token(a), "GET", settlement, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        String photo = staffPhoto();
        call(token(a), "GET", "/files/" + photo, null).andExpect(status().isNotFound()); // not on the statement yet
        confirm(review(Map.of("CEILING_LIGHT", "DAMAGED"), List.of(photo), null));
        call(token(a), "GET", settlement, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.code == 'CEILING_LIGHT')].condition").value("DAMAGED"))
                .andExpect(jsonPath("$.statement.changedItems[0]").value("CEILING_LIGHT"))
                .andExpect(jsonPath("$.photoIds.length()").value(1)).andExpect(jsonPath("$.photoIds[0]").value(photo));
        call(token(a), "GET", "/files/" + photo, null).andExpect(status().isOk())
                .andExpect(content().bytes(jpeg(7)));
        long stranger = student("SE130003", Gender.MALE);
        for (long other : new long[] {roommate, stranger}) {
            call(token(other), "GET", "/files/" + photo, null).andExpect(status().isNotFound());
            call(token(other), "GET", settlement, null).andExpect(status().isNotFound());
        }
    }

    /** Staff check out for the student: the photos are on the record, which the student already reads. */
    @Test
    void staffCheckOutPhotosAreOnTheRecord() throws Exception {
        clock.set(DEC_11);
        String photo = staffPhoto();
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"]}"
                .formatted(items(Map.of("DESK", "DAMAGED")), photo)).andExpect(status().isOk());
        call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.code == 'DESK')].condition").value("DAMAGED"))
                .andExpect(jsonPath("$.photoIds.length()").value(0));
        call(token(a), "GET", "/me/bookings/" + booking + "/inspections", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.kind == 'CHECK_OUT')].photoIds[0]").value(photo));
        call(token(a), "GET", "/files/" + photo, null).andExpect(status().isOk());
    }

    @Test
    void addedDamageNeedsPhoto() throws Exception {
        selfCheckOut();
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review",
                review(Map.of("CEILING_LIGHT", "DAMAGED"), List.of(), null))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PHOTO_REQUIRED"))
                .andExpect(jsonPath("$.details.code").value("CEILING_LIGHT"));
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review",
                review(Map.of("CEILING_LIGHT", "DAMAGED"), List.of(staffPhoto()), "\"damageAmount\":100000"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DAMAGE_REASON_REQUIRED"));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKOUT_PENDING");
        assertThat(count("SELECT count(*) FROM checkout_reviews")).isZero();
        call(bearer(Role.SUPER_ADMIN), "POST", "/admin/bookings/" + booking + "/checkout-review", review(Map.of(), List.of(), null))
                .andExpect(status().isForbidden());
    }

    // R5: TC-177
    @Test
    void acceptOnce() throws Exception {
        selfCheckOut();
        confirm(review(Map.of(), List.of(), null));
        long other = student("SE130002", Gender.MALE);
        call(token(other), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isNotFound());
        call(token(other), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isNotFound());
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"))
                .andExpect(jsonPath("$.refundAmount").value(0));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_OUT");
        assertThat(depositStatus()).isEqualTo("HELD"); // lát 23: settling never touches the deposit
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'SETTLEMENT'").query(String.class).single())
                .isEqualTo("STUDENT_ACCEPT");
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Đã quyết toán trả phòng'", a))
                .isEqualTo(1);
        call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"))
                .andExpect(jsonPath("$.finalSettlement.refundAmount").value(0));
    }

    @Test
    void concurrentAccept() throws Exception {
        selfCheckOut();
        confirm(review(Map.of(), List.of(), null));
        clock.set(DEC_11.plus(Duration.ofHours(72)).plusSeconds(60));
        String student = token(a);
        ConcurrencyIT.race(List.<Callable<MvcResult>>of(
                () -> {
                    jobs.tick(clock.instant(), true);
                    return null;
                },
                () -> call(student, "POST", "/me/bookings/" + booking + "/settlement/accept", null).andReturn()));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_OUT");
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'DAMAGE'")).isZero();
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'SETTLEMENT'")).isEqualTo(1);
    }

    @Test
    void timeout() throws Exception {
        selfCheckOut();
        confirm(review(Map.of(), List.of(), null));
        clock.set(DEC_11.plus(Duration.ofHours(72)).minusSeconds(60));
        jobs.tick(clock.instant(), true);
        assertThat(bookingStatus(booking)).isEqualTo("CHECKOUT_REVIEW");
        clock.set(DEC_11.plus(Duration.ofHours(72)));
        jobs.tick(clock.instant(), true);
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_OUT");
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'SETTLEMENT'").query(String.class).single())
                .isEqualTo("TIMEOUT");
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isEqualTo(1);
    }

    // R5: TC-175
    @Test
    void staffCheckOut() throws Exception {
        clock.set(DEC_11);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(allOk())).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CHECKOUT_REVIEW"))
                .andExpect(jsonPath("$.refundAmount").value(0));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKOUT_REVIEW");
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_OUT'")
                .param(booking).query(String.class).single()).isEqualTo("STAFF");
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'DOOR_CODE' AND room_id = ?", room)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(depositStatus()).isEqualTo("HELD");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'STAFF_CHECKOUT'")).isEqualTo(1);
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk());
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_OUT");

        long dropped = student("SE130003", Gender.MALE, "DROPPED");
        long assigned = booking(dropped, bed(room, "B2"), fall, "ASSIGNED");
        heldDeposit(dropped);
        call(staff, "POST", "/admin/bookings/" + assigned + "/check-out", "{\"leaveReason\":\"VOLUNTARY\",\"items\":[],\"photoIds\":[]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookingStatus").value("CANCELLED"));
        assertThat(bookingStatus(assigned)).isEqualTo("CANCELLED");
        assertThat(count("SELECT count(*) FROM checkout_settlements WHERE booking_id = ?", assigned)).isEqualTo(1); // VOLUNTARY 0%, no deposit (lát 23)
    }

    /** A self check-in whose record is still due: the staff check-out closes it first, so damage counts (review fix). */
    @Test
    void staffCheckOutBeforeCheckInRecordChargesDamage() throws Exception {
        long b = student("SE130004", Gender.MALE);
        long pending = booking(b, bed(room, "B3"), fall, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET checkin_report_due_at = ? WHERE id = ?")
                .params(Timestamp.from(DEC_11.plus(Duration.ofHours(24))), pending).update();
        heldDeposit(b);
        clock.set(DEC_11);
        String body = "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(items(Map.of("DESK", "DAMAGED")));
        for (String path : List.of("/check-out/preview", "/check-out")) { // the preview shows what is sent
            call(staff, "POST", "/admin/bookings/" + pending + path, body).andExpect(status().isOk())
                    .andExpect(jsonPath("$.defaultDamage").value(600000))
                    .andExpect(jsonPath("$.damageAmount").value(600000))
                    .andExpect(jsonPath("$.changedItems[0]").value("DESK"))
                    .andExpect(jsonPath("$.changedItems.length()").value(1))
                    .andExpect(jsonPath("$.damageInvoiceAmount").value(600000)) // in full, no deposit (lát 23)
                    .andExpect(jsonPath("$.refundAmount").value(0));
            int written = path.endsWith("/preview") ? 0 : 1;
            assertThat(count("SELECT count(*) FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_IN'", pending))
                    .isEqualTo(written);
            assertThat(count("SELECT count(*) FROM damage_charges WHERE booking_id = ?", pending)).isEqualTo(written);
            assertThat(count("SELECT count(*) FROM checkout_reviews WHERE booking_id = ?", pending)).isEqualTo(written);
        }
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_IN'")
                .param(pending).query(String.class).single()).isEqualTo("AUTO");
    }

    /** Same, on the bed of an earlier stay recorded with the desk broken: the close writes all OK, so does the preview. */
    @Test
    void previewOfDueCheckInIgnoresEarlierStay() throws Exception {
        long b = student("SE130006", Gender.MALE);
        long bedId = bed(room, "B3");
        long earlier = booking(b, bedId, fall, "CHECKED_OUT");
        checkInRecord(earlier, "DESK");
        long pending = booking(b, bedId, fall, "CHECKED_IN");
        jdbc.sql("UPDATE bookings SET previous_booking_id = ?, checkin_report_due_at = ? WHERE id = ?")
                .params(earlier, Timestamp.from(DEC_11.plus(Duration.ofHours(24))), pending).update();
        clock.set(DEC_11);
        String body = "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(items(Map.of("DESK", "DAMAGED")));
        for (String path : List.of("/check-out/preview", "/check-out")) {
            call(staff, "POST", "/admin/bookings/" + pending + path, body).andExpect(status().isOk())
                    .andExpect(jsonPath("$.damageAmount").value(600000));
        }
    }

    /** A pending check-in record follows the booking to its new bed (review fix): the job still closes it. */
    @Test
    void transferKeepsCheckInReportDue() throws Exception {
        long b = student("SE130005", Gender.MALE);
        long pending = booking(b, bed(room, "B3"), fall, "CHECKED_IN");
        Instant due = NOW.plus(Duration.ofHours(24));
        jdbc.sql("UPDATE bookings SET checkin_report_due_at = ? WHERE id = ?").params(Timestamp.from(due), pending).update();
        long target = bed(room(r4, "103", Gender.MALE), "B1");
        long moved = ((Number) read(call(manager, "POST", "/admin/bookings/" + pending + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Đổi phòng\"}".formatted(target)).andExpect(status().isOk()),
                "$.booking.id")).longValue();
        clock.set(due.plusSeconds(60));
        jobs.tick(clock.instant(), true);
        assertThat(jdbc.sql("SELECT submitted_by_role FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_IN'")
                .param(moved).query(String.class).single()).isEqualTo("AUTO");
    }

    @Test
    void transferOpensDoorCodeTask() throws Exception {
        long target = bed(room(r4, "102", Gender.MALE), "B1");
        call(manager, "POST", "/admin/bookings/" + booking + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Đổi phòng\"}".formatted(target)).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM staff_tasks WHERE type = 'DOOR_CODE' AND room_id = ?", room)).isEqualTo(1);
    }

    // ---- lát 23, lỗi 58 và 59

    // R5: TC-036
    @Test
    void accept_withCurrentReviewedAt_settles() throws Exception {
        selfCheckOut();
        confirm(review(Map.of(), List.of(), null));
        String reviewedAt = read(call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null)
                .andExpect(status().isOk()), "$.reviewedAt");
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", "{\"reviewedAt\":\"" + reviewedAt + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"));
    }

    @Test
    void accept_withOldReviewedAt_409() throws Exception {
        selfCheckOut();
        confirm(review(Map.of(), List.of(), null));
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", "{\"reviewedAt\":\"2026-12-10T03:00:00Z\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STATEMENT_CHANGED"));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKOUT_REVIEW");
    }

    @Test
    void accept_withoutBody_keepsOldBehaviour() throws Exception {
        selfCheckOut();
        confirm(review(Map.of(), List.of(), null));
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk());
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_OUT");
    }

    @Test
    void studentStatement_showsDamageReason() throws Exception {
        selfCheckOut();
        confirm(review(Map.of("CEILING_LIGHT", "DAMAGED"), List.of(staffPhoto()),
                "\"damageAmount\":100000,\"damageReason\":\"Vỡ kính do va đập\""));
        call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.damageReason").value("Vỡ kính do va đập"));
    }

    @Test
    void studentStatement_noOverride_nullReason() throws Exception {
        selfCheckOut();
        confirm(review(Map.of("CEILING_LIGHT", "DAMAGED"), List.of(staffPhoto()), null));
        call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.damageReason").doesNotExist());
    }

    /** Review lát 23: client đọc reviewedAt vào kiểu chỉ giữ mili giây (JS Date) vẫn đồng ý được. */
    @Test
    void accept_withMillisecondReviewedAt_settles() throws Exception {
        clock.set(DEC_11);
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, booking, "CHECK_OUT", 2))).andExpect(status().isOk());
        clock.set(DEC_11.plusNanos(123_456_000));
        confirm(review(Map.of(), List.of(), null));
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", "{\"reviewedAt\":\"2026-12-11T03:00:00.123Z\"}")
                .andExpect(status().isOk());
    }
}
