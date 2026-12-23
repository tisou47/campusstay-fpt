package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.registration.QuotaService;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec §8.1, §7.2 and tests 5, 6, 14: manager transfers. SPRING_2027 ACTIVE, clock 2027-03-01 (60 of 116 days
 * left); R4 3,000,000, R2 4,200,000 → difference 1,200,000 × 60/116 = 620,689 → 620,000.
 */
class TransferIT extends OperationsTestBase {

    static final Instant MARCH_1 = Instant.parse("2027-03-01T03:00:00Z");

    @Autowired TransactionTemplate tx;
    @Autowired QuotaService quota;

    long student;
    long booking;
    long r4Room;
    long r2Room;

    @BeforeEach
    void checkedInOnR4() {
        jdbc.sql("UPDATE academic_terms SET status = 'ACTIVE' WHERE id = ?").param(spring).update();
        clock.set(MARCH_1);
        student = student("SE180001", Gender.MALE);
        r4Room = room(r4, "101", Gender.MALE);
        r2Room = room(r2, "201", Gender.MALE);
        booking = booking(student, bed(r4Room, "B1"), spring, "CHECKED_IN");
    }

    ResultActions transfer(String token, long bookingId, long bedId) throws Exception {
        return call(token, "POST", "/admin/bookings/" + bookingId + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(bedId));
    }

    // R5: TC-171
    @Test
    void upToAPricierRoom_oldTransferred_newLinked_roomDiffInvoice() throws Exception {
        long newId = ((Number) read(transfer(manager, booking, bed(r2Room, "B2")).andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.booking.checkInDate").value("2027-03-01"))
                .andExpect(jsonPath("$.booking.previousBookingId").value(booking))
                .andExpect(jsonPath("$.booking.roomNumber").value("201"))
                .andExpect(jsonPath("$.diff").value(620000)), "$.booking.id")).longValue();
        Map<String, Object> old = jdbc.sql("SELECT status, check_out_date, bed_space_id FROM bookings WHERE id = ?").param(booking)
                .query().singleRow();
        assertThat(old).containsEntry("status", "TRANSFERRED").containsEntry("bed_space_id", bed(r4Room, "B1"));
        assertThat(old.get("check_out_date").toString()).isEqualTo("2027-03-01");
        assertThat(jdbc.sql("SELECT note FROM bookings WHERE id = ?").param(newId).query(String.class).single()).isEqualTo("Phòng cũ ồn");
        Map<String, Object> inv = jdbc.sql("SELECT * FROM invoices WHERE kind = 'ROOM_DIFF'").query().singleRow();
        assertThat(money(inv.get("amount"))).isEqualByComparingTo("620000");
        assertThat(((Number) inv.get("booking_id")).longValue()).isEqualTo(newId);
        assertThat(((Timestamp) inv.get("due_at")).toInstant()).isEqualTo(MARCH_1.plus(Duration.ofDays(7)));
        assertThat(refunds(student)).isEmpty();
        assertThat(jdbc.sql("SELECT description FROM invoice_lines WHERE invoice_id = ?").param(inv.get("id")).query(String.class).single())
                .isEqualTo("Chênh lệch giá khi đổi sang phòng đắt hơn: (4.200.000 đ − 3.000.000 đ) × 60/116 đêm còn lại của kỳ,"
                        + " làm tròn xuống nghìn đồng");
        // the student's room diff shows on their invoices page
        call(token(student), "GET", "/me/invoices", null).andExpect(jsonPath("$[?(@.kind == 'ROOM_DIFF')]", hasSize(1)));
    }

    // R5: TC-074
    @Test
    void downToACheaperRoom_roomDiffRefund() throws Exception {
        long onR2 = booking(student("SE180002", Gender.MALE), bed(r2Room, "B1"), spring, "CHECKED_IN");
        long s2 = jdbc.sql("SELECT student_id FROM bookings WHERE id = ?").param(onR2).query(Long.class).single();
        transfer(manager, onR2, bed(r4Room, "B2")).andExpect(status().isOk()).andExpect(jsonPath("$.diff").value(-620000));
        assertThat(refunds(s2)).hasSize(1);
        assertThat(refunds(s2).getFirst()).containsEntry("kind", "ROOM_DIFF");
        assertThat(money(refunds(s2).getFirst().get("amount"))).isEqualByComparingTo("620000");
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
    }

    // R5: TC-075
    @Test
    void modeNone_noInvoiceNoRefund() throws Exception {
        setting(SettingKey.ROOM_DIFF_MODE, "NONE");
        transfer(manager, booking, bed(r2Room, "B1")).andExpect(status().isOk()).andExpect(jsonPath("$.diff").value(0));
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
    }

    @Test
    void assignedStaysAssigned_andTwiceInADayIsAllowed() throws Exception {
        long assigned = booking(student("SE180002", Gender.MALE), bed(r4Room, "B2"), spring, "ASSIGNED");
        long first = ((Number) read(transfer(manager, assigned, bed(r4Room, "B3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.booking.checkInDate").doesNotExist()), "$.booking.id")).longValue();
        transfer(manager, first, bed(r4Room, "B4")).andExpect(status().isOk());
        assertThat(bookingStatus(first)).isEqualTo("TRANSFERRED");
    }

    // R5: TC-076
    @Test
    void targetRules_genderTakenUnavailable_reason_role() throws Exception {
        long female = room(r4, "301", Gender.FEMALE);
        transfer(manager, booking, bed(female, "B1")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("WRONG_GENDER"));
        booking(student("SE180002", Gender.MALE), bed(r2Room, "B1"), spring, "CHECKED_IN");
        transfer(manager, booking, bed(r2Room, "B1")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_TAKEN"));
        transfer(manager, booking, bed(r4Room, "B1")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_TAKEN"));
        jdbc.sql("UPDATE bed_spaces SET status = 'MAINTENANCE' WHERE id = ?").param(bed(r2Room, "B2")).update();
        transfer(manager, booking, bed(r2Room, "B2")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_UNAVAILABLE"));
        call(manager, "POST", "/admin/bookings/" + booking + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\" \"}".formatted(bed(r4Room, "B2"))).andExpect(status().isBadRequest());
        transfer(staff, booking, bed(r4Room, "B2")).andExpect(status().isForbidden());
        transfer(manager, booking, 999_999).andExpect(status().isNotFound());
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN");
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(booking).update();
        transfer(manager, booking, bed(r4Room, "B2")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    // R5: TC-179
    @Test
    void overstayBooking_cannotBeTransferred() throws Exception {
        jdbc.sql("UPDATE bookings SET status = 'OVERSTAY' WHERE id = ?").param(booking).update();
        transfer(manager, booking, bed(r4Room, "B2")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        assertThat(bookingStatus(booking)).isEqualTo("OVERSTAY");
    }

    @Test
    void targets_freeBedsOfTheStudentsGender_withTheDifference() throws Exception {
        room(r4, "301", Gender.FEMALE);
        booking(student("SE180002", Gender.MALE), bed(r2Room, "B1"), spring, "ASSIGNED");
        call(manager, "GET", "/admin/bookings/" + booking + "/transfer-targets", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4))) // R4-101 B2..B4 and R2-201 B2
                .andExpect(jsonPath("$[?(@.bedSpaceId == %d)].diff".formatted(bed(r2Room, "B2"))).value(620000))
                .andExpect(jsonPath("$[?(@.bedSpaceId == %d)].diff".formatted(bed(r4Room, "B2"))).value(0));
    }

    /** Two managers move two students into the same free bed at the same moment: one wins. */
    // R5: TC-077
    @Test
    void twoTransfersIntoOneBed_inParallel_onlyOneSucceeds() throws Exception {
        long other = booking(student("SE180002", Gender.MALE), bed(r4Room, "B2"), spring, "CHECKED_IN");
        String manager2 = bearer(Role.DORM_MANAGER);
        long target = bed(r2Room, "B1");
        CountDownLatch locked = new CountDownLatch(1);
        // Hold the target cluster's quota lock so both transfers are waiting inside their transactions.
        CompletableFuture<Void> holder = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            quota.lock(spring, r2, Gender.MALE);
            locked.countDown();
            sleep(1500);
        }));
        assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Integer> a = CompletableFuture.supplyAsync(() -> statusOf(manager, booking, target));
        CompletableFuture<Integer> b = CompletableFuture.supplyAsync(() -> statusOf(manager2, other, target));
        holder.get(10, TimeUnit.SECONDS);
        assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(200, 409);
        assertThat(count("SELECT count(*) FROM bookings WHERE bed_space_id = ? AND status IN ('ASSIGNED', 'CHECKED_IN')", target))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM bookings WHERE status = 'TRANSFERRED'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'ROOM_DIFF'")).isEqualTo(1);
    }

    /** Review I2: a renewer moved off their renewal bed gives that bed back. */
    @Test
    void renewalBedFreedAfterTheRenewerIsMoved() throws Exception {
        long renewer = student("SE180002", Gender.MALE);
        long renewalBed = bed(r4Room, "B2");
        long app = jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status,
                            renewal_bed_space_id, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'RENEWAL', 'ALLOCATED', ?, now(), now()) RETURNING id""")
                .params(renewer, spring, r4, renewalBed).query(Long.class).single();
        long renewed = booking(renewer, renewalBed, spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(app, renewed).update();
        transfer(manager, renewed, bed(r4Room, "B3")).andExpect(status().isOk());
        transfer(manager, booking, renewalBed).andExpect(status().isOk());
    }

    /** Review I3: a room type with no price this term moves no money (no refund of the whole fee). */
    @Test
    void toAnUnpricedRoomType_noDifference() throws Exception {
        long unpriced = room(roomType("R3", 3), "301", Gender.MALE);
        call(manager, "GET", "/admin/bookings/" + booking + "/transfer-targets", null)
                .andExpect(jsonPath("$[?(@.bedSpaceId == %d)].diff".formatted(bed(unpriced, "B1"))).value(0));
        transfer(manager, booking, bed(unpriced, "B1")).andExpect(status().isOk()).andExpect(jsonPath("$.diff").value(0));
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(count("SELECT count(*) FROM invoices")).isZero();
    }

    /** Review I4: moving into another cluster needs a free quota place there; inside the cluster it does not. */
    @Test
    void intoAFullCluster_quotaFull() throws Exception {
        for (String code : List.of("SE180008", "SE180009")) {
            jdbc.sql("""
                            INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                            VALUES (?, ?, ?, 'MALE', 'NEW', 'PAID_WAITING_ALLOCATION', now(), now())""")
                    .params(student(code, Gender.MALE), spring, r2).update();
        }
        transfer(manager, booking, bed(r2Room, "B1")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("QUOTA_FULL"));
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN");
        transfer(manager, booking, bed(r4Room, "B2")).andExpect(status().isOk());
    }

    private int statusOf(String token, long bookingId, long bedId) {
        try {
            return transfer(token, bookingId, bedId).andReturn().getResponse().getStatus();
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
