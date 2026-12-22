package vn.edu.fpt.campusstay.termination;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;
import vn.edu.fpt.campusstay.payment.PaymentService;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What a decision does to the student's next term (spec 2026-12-22 cham-dut-giua-ky §4.2 rule 3). */
class TerminationNextTermIT extends OperationsTestBase {
    private static final String ADMIN = "/admin/terminations";
    private static final String APPLY = "/me/applications";

    @Autowired PaymentService payments;
    @Autowired JobRunner jobs;

    private long student;
    private long room;
    private long stay;

    @BeforeEach
    void stay() {
        room = room(r4, "101", Gender.MALE);
        room(r4, "102", Gender.MALE);
        student = student("SE180001", Gender.MALE);
        stay = booking(student, bed(room, "B1"), fall, "CHECKED_IN");
        windows("registration", "renewal");
    }

    /** SPRING_2027 takes {@code open} applications now, not {@code closed} ones. */
    private void windows(String open, String closed) {
        jdbc.sql("UPDATE academic_terms SET %s_open_at = ?, %s_close_at = ?, %s_open_at = NULL, %s_close_at = NULL WHERE id = ?"
                        .formatted(open, open, closed, closed))
                .params(ts(NOW.minus(Duration.ofDays(1))), ts(NOW.plus(Duration.ofDays(9))), spring).update();
    }

    private ResultActions decide(String reason) throws Exception {
        return call(manager, "POST", ADMIN, TerminationIT.body(stay, reason, "Lý do đủ dài rồi", "2026-12-15"));
    }

    private long apply() throws Exception {
        return id(call(token(student), "POST", APPLY, "{\"type\":\"NEW\",\"roomTypeId\":" + r4 + "}").andExpect(status().isCreated()));
    }

    private long renew() throws Exception {
        windows("renewal", "registration");
        return id(call(token(student), "POST", APPLY, "{\"type\":\"RENEWAL\"}").andExpect(status().isCreated()));
    }

    private void pay(long application, long amount) {
        String code = jdbc.sql("SELECT code FROM invoices WHERE application_id = ?").param(application).query(String.class).single();
        payments.receive("TEST", "T" + System.nanoTime(), BigDecimal.valueOf(amount), code, clock.instant(), null).orElseThrow();
    }

    /** As the allocation does it. */
    private long assign(long application, long bed) {
        long b = booking(student, bed, spring, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET application_id = ? WHERE id = ?").params(application, b).update();
        jdbc.sql("UPDATE room_applications SET status = 'ALLOCATED' WHERE id = ?").param(application).update();
        return b;
    }

    private String appStatus(long application) {
        return jdbc.sql("SELECT status FROM room_applications WHERE id = ?").param(application).query(String.class).single();
    }

    /** Everything on its way back to the student: overpayments and cancelled applications, and refunds of stays. */
    private long goingBack() {
        return count("""
                SELECT (SELECT coalesce(sum(refund_due), 0) FROM payment_transactions)::bigint
                     + (SELECT coalesce(sum(amount), 0) FROM refunds WHERE student_id = ?)::bigint""", student);
    }

    @Test
    void pendingApplicationIsCancelled_nothingToRefund() throws Exception {
        long app = apply();
        decide("DISCIPLINE").andExpect(status().isCreated());
        assertThat(appStatus(app)).isEqualTo("CANCELLED");
        assertThat(goingBack()).isZero();
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE title = 'Quyết định rời ký túc xá'").query(String.class).single())
                .contains("SPRING2027");
    }

    @Test
    void paidApplicationIsCancelled_allMoneyGoesBack() throws Exception {
        long app = apply();
        pay(app, 3_000_000);
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        decide("DISCIPLINE").andExpect(status().isCreated());
        assertThat(appStatus(app)).isEqualTo("CANCELLED");
        assertThat(goingBack()).isEqualTo(3_000_000);
    }

    @Test
    void assignedNextTermIsReleased_inFullEvenForDiscipline() throws Exception {
        long app = apply();
        pay(app, 3_000_000);
        long next = assign(app, bed(room, "B2"));
        decide("DISCIPLINE").andExpect(status().isCreated());
        assertThat(bookingStatus(next)).isEqualTo("CANCELLED");
        assertThat(appStatus(app)).isEqualTo("CANCELLED");
        assertThat(goingBack()).isEqualTo(3_000_000);
        assertThat(bookingStatus(stay)).isEqualTo("CHECKED_IN");
    }

    @Test
    void assignedNextTermRefundsOnlyWhatWasPaid() throws Exception {
        long app = apply();
        pay(app, 3_000_000);
        long next = assign(app, bed(room, "B2"));
        long r2Room = room(r2, "201", Gender.MALE);
        long moved = ((Number) read(call(manager, "POST", "/admin/bookings/" + next + "/transfer",
                "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}".formatted(bed(r2Room, "B1"))).andExpect(status().isOk()),
                "$.booking.id")).longValue();
        decide("SCHOOL").andExpect(status().isCreated());
        assertThat(bookingStatus(moved)).isEqualTo("CANCELLED");
        assertThat(goingBack()).isEqualTo(3_000_000);
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE kind = 'ROOM_DIFF'").query(String.class).single()).isEqualTo("CANCELLED");
    }

    /** Pays 3.000.000 for R4, then the manager moves the next-term bed to the 4.200.000 R2. */
    private long paidThenMovedToDearer() throws Exception {
        long app = apply();
        pay(app, 3_000_000);
        long next = assign(app, bed(room, "B2"));
        call(manager, "POST", "/admin/bookings/" + next + "/transfer", "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}"
                .formatted(bed(room(r2, "201", Gender.MALE), "B1"))).andExpect(status().isOk());
        return app;
    }

    @Test
    void writtenOffDifferenceIsNotPaidOut() throws Exception {
        paidThenMovedToDearer();
        long diff = jdbc.sql("SELECT id FROM invoices WHERE kind = 'ROOM_DIFF'").query(Long.class).single();
        call(accountant, "POST", "/admin/invoices/" + diff + "/write-off", "{\"reason\":\"Quản lý chuyển phòng, sinh viên không phải trả\"}")
                .andExpect(status().isOk());
        decide("SCHOOL").andExpect(status().isCreated());
        assertThat(goingBack()).isEqualTo(3_000_000);
    }

    @Test
    void withoutDifferenceInvoices_exactlyWhatWasPaidGoesBack() throws Exception {
        setting(SettingKey.ROOM_DIFF_MODE, "NONE");
        paidThenMovedToDearer();
        decide("SCHOOL").andExpect(status().isCreated());
        assertThat(goingBack()).isEqualTo(3_000_000);
    }

    @Test
    void paidDifferenceGoesBackToo_andACheaperRoomsRefundIsNotGivenTwice() throws Exception {
        paidThenMovedToDearer();
        String code = jdbc.sql("SELECT code FROM invoices WHERE kind = 'ROOM_DIFF'").query(String.class).single();
        payments.receive("TEST", "D1", BigDecimal.valueOf(1_200_000), code, clock.instant(), null).orElseThrow();
        long dearer = jdbc.sql("SELECT id FROM bookings WHERE term_id = ? AND status = 'ASSIGNED'").param(spring).query(Long.class).single();
        call(manager, "POST", "/admin/bookings/" + dearer + "/transfer", "{\"bedSpaceId\":%d,\"reason\":\"Phòng cũ ồn\"}"
                .formatted(bed(room, "B3"))).andExpect(status().isOk());
        assertThat(goingBack()).isEqualTo(1_200_000); // the cheaper room's own refund
        decide("SCHOOL").andExpect(status().isCreated());
        assertThat(goingBack()).isEqualTo(4_200_000);
    }

    @Test
    void sameBedRenewalNeverRollsOver() throws Exception {
        long app = renew();
        pay(app, 3_000_000);
        assertThat(appStatus(app)).isEqualTo("ALLOCATED");
        decide("DISCIPLINE").andExpect(status().isCreated());
        assertThat(goingBack()).isEqualTo(3_000_000);
        for (String day : List.of("2027-01-03", "2027-01-05")) {
            clock.set(Instant.parse(day + "T03:00:00Z"));
            jobs.tick(clock.instant(), true);
        }
        assertThat(bookingStatus(stay)).isEqualTo("OVERSTAY");
        assertThat(count("SELECT count(*) FROM bookings WHERE student_id = ? AND status = 'CHECKED_IN'", student)).isZero();
    }

    @Test
    void latePaymentDoesNotRestoreTheApplication() throws Exception {
        long app = renew();
        clock.set(NOW.plus(Duration.ofDays(2)));
        decide("DISCIPLINE").andExpect(status().isCreated());
        pay(app, 3_000_000);
        assertThat(appStatus(app)).isEqualTo("LATE_PAYMENT_HOLD");
        assertThat(goingBack()).isEqualTo(3_000_000);
        assertThat(count("SELECT count(*) FROM bookings WHERE term_id = ?", spring)).isZero();
    }

    @Test
    void previewChangesNothing() throws Exception {
        String preview = ADMIN + "/preview?bookingId=" + stay;
        call(manager, "GET", preview, null).andExpect(status().isOk()).andExpect(jsonPath("$.nextTerms.length()").value(0));
        long app = apply();
        pay(app, 1_000_000);
        call(manager, "GET", preview, null).andExpect(jsonPath("$.nextTerms[0].status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.nextTerms[0].termName").value("SPRING2027"))
                .andExpect(jsonPath("$.nextTerms[0].refund").value(1_000_000));
        pay(app, 2_000_000);
        long next = assign(app, bed(room, "B2"));
        call(manager, "GET", preview, null).andExpect(jsonPath("$.nextTerms[0].status").value("ALLOCATED"))
                .andExpect(jsonPath("$.nextTerms[0].refund").value(3_000_000));
        assertThat(bookingStatus(next)).isEqualTo("ASSIGNED");
        assertThat(appStatus(app)).isEqualTo("ALLOCATED");
        assertThat(goingBack()).isZero();
        call(staff, "GET", preview, null).andExpect(status().isForbidden());
    }

    @Test
    void cancellingTheDecisionKeepsNextTermCancelled() throws Exception {
        long app = apply();
        long id = id(decide("DISCIPLINE"));
        call(token(student), "POST", APPLY, "{\"type\":\"NEW\",\"roomTypeId\":" + r4 + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERMINATION_OPEN"));
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Đã xem xét lại hồ sơ\"}").andExpect(status().isOk());
        assertThat(appStatus(app)).isEqualTo("CANCELLED");
        apply();
    }

    @Test
    void twoManagersAtOnce() throws Exception {
        long app = apply();
        pay(app, 3_000_000);
        assign(app, bed(room, "B2"));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier start = new CyclicBarrier(2);
            List<Future<Integer>> both = List.of(1, 2).stream().map(i -> pool.submit(() -> {
                start.await();
                return decide("DISCIPLINE").andReturn().getResponse().getStatus();
            })).toList();
            assertThat(List.of(both.get(0).get(30, TimeUnit.SECONDS), both.get(1).get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(goingBack()).isEqualTo(3_000_000);
    }

    @Test
    void alreadyMovedIntoTheNextTerm() throws Exception {
        long app = apply();
        pay(app, 3_000_000);
        long next = assign(app, bed(room, "B2"));
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN' WHERE id = ?").param(next).update();
        decide("DISCIPLINE").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        assertThat(count("SELECT count(*) FROM terminations")).isZero();
        assertThat(appStatus(app)).isEqualTo("ALLOCATED");
        assertThat(goingBack()).isZero();
    }
}
