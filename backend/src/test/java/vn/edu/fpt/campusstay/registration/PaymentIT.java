package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.payment.InvoiceService;

import java.sql.Timestamp;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 9 tests 4–9, 11 and 12 (second case): money arriving on an invoice, through the webhook's own service. */
class PaymentIT extends PaymentTestBase {

    static final long ROOM_PRICE = 3_000_000;
    static final long TOTAL = ROOM_PRICE; // no deposit since lát 23

    @Autowired InvoiceService invoices;

    long r4;
    long room;

    @BeforeEach
    void setUp() {
        resetDeposit();
        r4 = roomType("R4", 4);
        room = room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, ROOM_PRICE);
    }

    long newApplication(String studentCode) throws Exception {
        return id(applyNew(token(student(studentCode, Gender.MALE)), r4).andExpect(status().isCreated()));
    }

    /** An lives in DOM_A-101 / B2 in FALL_2026 with a HELD deposit and renews it. */
    long anRenews() throws Exception {
        long anId = student("SE180001", Gender.MALE);
        booking(anId, bed(room, "B2"), fall, "CHECKED_IN");
        heldDeposit(anId);
        inRenewalWindow();
        return id(call(token(anId), "POST", "/me/applications", """
                {"type":"RENEWAL"}""").andExpect(status().isCreated()));
    }

    // R5: TC-154
    @Test
    void fullPayment_newApplication_waitsForAllocation_noDepositHeld() throws Exception {
        long app = newApplication("SE180001");
        long tx = pay(code(app), TOTAL);

        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(invoiceOf(app)).containsEntry("status", "PAID");
        assertThat(money(invoiceOf(app).get("paid_amount"))).isEqualByComparingTo("3000000");
        assertThat(tx(tx)).containsEntry("result", "MATCHED").containsEntry("invoice_id", invoiceId(app));
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("0");
        long studentId = jdbc.sql("SELECT student_id FROM room_applications WHERE id = ?").param(app).query(Long.class).single();
        assertThat(heldDeposits(studentId)).isZero();
    }

    // R5: TC-155
    @Test
    void fullPayment_renewal_isAllocatedOnTheOldBed() throws Exception {
        long app = anRenews();
        pay(code(app), ROOM_PRICE);

        assertThat(appStatus(app)).isEqualTo("ALLOCATED");
        assertThat(jdbc.sql("SELECT bed_space_id FROM bookings WHERE application_id = ? AND status = 'ASSIGNED'")
                .param(app).query(Long.class).single()).isEqualTo(bed(room, "B2"));
    }

    // R5: TC-183
    @Test
    void underpaidThenTopUp_accumulates_andTheQrAsksForTheRest() throws Exception {
        long app = newApplication("SE180001");
        Timestamp hold = (Timestamp) jdbc.sql("SELECT hold_expires_at FROM room_applications WHERE id = ?").param(app)
                .query().singleValue();

        long first = pay(code(app), 1_000_000);
        assertThat(tx(first)).containsEntry("result", "UNDERPAID");
        assertThat(invoiceOf(app)).containsEntry("status", "PARTIALLY_PAID");
        assertThat(appStatus(app)).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbc.sql("SELECT hold_expires_at FROM room_applications WHERE id = ?").param(app).query().singleValue())
                .isEqualTo(hold);
        InvoiceService.InvoiceView view = invoices.get(invoiceId(app));
        assertThat(view.remaining()).isEqualByComparingTo("2000000");
        assertThat(view.payment().qrUrl()).contains("amount=2000000&addInfo=SEVQR%20" + code(app));

        long second = pay("chuyen them " + code(app), 2_000_000);
        assertThat(tx(second)).containsEntry("result", "MATCHED");
        assertThat(invoiceOf(app)).containsEntry("status", "PAID");
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(invoices.get(invoiceId(app)).payment()).isNull();
    }

    // R5: TC-189
    @Test
    void overpaid_refundsTheExcess_andMoneyOnAPaidInvoiceGoesBackInFull() throws Exception {
        long app = newApplication("SE180001");
        long tx = pay(code(app), TOTAL + 200_000);
        assertThat(tx(tx)).containsEntry("result", "OVERPAID");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("200000");
        assertThat(invoiceOf(app)).containsEntry("status", "PAID");
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");

        long again = pay(code(app), 3_000_000);
        assertThat(tx(again)).containsEntry("result", "OVERPAID");
        assertThat(money(tx(again).get("refund_due"))).isEqualByComparingTo("3000000");
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
    }

    // R5: TC-158
    @Test
    void late_withASlotLeft_restoresTheApplication() throws Exception {
        long app = newApplication("SE180001");
        clock.set(NOW.plus(DAY.multipliedBy(2)));
        long part = pay(code(app), 1_000_000);
        assertThat(tx(part)).containsEntry("result", "LATE");
        assertThat(appStatus(app)).isIn("PENDING_PAYMENT", "EXPIRED");

        long rest = pay(code(app), 2_000_000);
        assertThat(tx(rest)).containsEntry("result", "LATE");
        assertThat(money(tx(rest).get("refund_due"))).isEqualByComparingTo("0");
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(invoiceOf(app)).containsEntry("status", "PAID");
    }

    /** Module quyền riêng tư: an erased student gets the money back, not a bed. */
    @Test
    void late_afterTheStudentWasErased_isRefunded_evenWithASlotLeft() throws Exception {
        long r1 = roomType("R1", 1);
        room(buildingA, r1, "102", Gender.MALE);
        price(spring, r1, 1_000_000);
        long s = student("SE180001", Gender.MALE);
        long app = id(applyNew(token(s), r1));
        clock.set(NOW.plus(DAY.multipliedBy(2)));
        jdbc.sql("UPDATE students SET erased_at = now() WHERE id = ?").param(s).update();

        long tx = pay(code(app), 1_500_000);

        assertThat(appStatus(app)).isEqualTo("LATE_PAYMENT_HOLD");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("1500000");
    }

    // R5: TC-159
    @Test
    void late_withNoSlotLeft_goesOnHold_andEverythingIsRefunded() throws Exception {
        long r1 = roomType("R1", 1);
        room(buildingA, r1, "102", Gender.MALE);
        price(spring, r1, 1_000_000);
        long app = id(applyNew(token(student("SE180001", Gender.MALE)), r1));
        clock.set(NOW.plus(DAY.multipliedBy(2)));
        long part = pay(code(app), 400_000);
        id(applyNew(token(student("SE180002", Gender.MALE)), r1).andExpect(status().isCreated())); // takes the last slot

        long rest = pay(code(app), 1_100_000);

        assertThat(appStatus(app)).isEqualTo("LATE_PAYMENT_HOLD");
        assertThat(invoiceOf(app)).containsEntry("status", "CANCELLED"); // all of it goes back (bug 27)
        assertThat(tx(rest)).containsEntry("result", "LATE");
        assertThat(money(tx(rest).get("refund_due"))).isEqualByComparingTo("1100000");
        assertThat(money(tx(part).get("refund_due"))).isEqualByComparingTo("400000");
        long studentId = jdbc.sql("SELECT student_id FROM room_applications WHERE id = ?").param(app).query(Long.class).single();
        assertThat(heldDeposits(studentId)).isZero();
    }

    @Test
    void lateHold_fullyRefunded_studentCanApplyAgain() throws Exception {
        long r1 = roomType("R1", 1);
        room(buildingA, r1, "102", Gender.MALE);
        price(spring, r1, 2_500_000);
        String a = token(student("SE180001", Gender.MALE));
        long first = id(applyNew(a, r1));
        clock.set(NOW.plus(DAY.multipliedBy(2)));
        long b = id(applyNew(token(student("SE180002", Gender.MALE)), r1).andExpect(status().isCreated()));

        long paid = pay(code(first), 2_500_000);
        assertThat(appStatus(first)).isEqualTo("LATE_PAYMENT_HOLD");
        assertThat(invoiceOf(first)).containsEntry("status", "CANCELLED");
        assertThat(money(tx(paid).get("refund_due"))).isEqualByComparingTo("2500000");
        call(a, "GET", "/me/registration", null).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.current").doesNotExist());

        call(token(jdbc.sql("SELECT student_id FROM room_applications WHERE id = ?").param(b).query(Long.class).single()),
                "POST", "/me/applications/" + b + "/cancel", null).andExpect(status().isOk());
        long second = id(applyNew(a, r1).andExpect(status().isCreated()));

        clock.set(NOW.plus(DAY.multipliedBy(4)));
        applyNew(token(student("SE180003", Gender.MALE)), r1).andExpect(status().isCreated()); // the slot is gone again
        pay(code(second), 2_500_000);
        assertThat(appStatus(second)).isEqualTo("LATE_PAYMENT_HOLD");

        call(a, "GET", "/me/invoices", null).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[?(@.status == 'CANCELLED')].transactions[*].refundDue").value(
                        org.hamcrest.Matchers.hasItem(2500000)));
    }

    @Test
    void lateRenewal_whenTheOldBedWasTakenMeanwhile_goesOnHold() throws Exception {
        long app = anRenews();
        clock.set(NOW.minus(DAY.multipliedBy(5)));
        booking(student("SE180002", Gender.MALE), bed(room, "B2"), spring, "ASSIGNED");

        long tx = pay(code(app), ROOM_PRICE);

        assertThat(appStatus(app)).isEqualTo("LATE_PAYMENT_HOLD");
        assertThat(tx(tx)).containsEntry("result", "LATE");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("3000000");
    }

    /** Đợt 2 spec §4.5: restored after the move-in day, it gets the full NO_SHOW_DAYS from today, not a bed lost tomorrow. */
    @Test
    void lateRestoredRenewal_keepsItsBed() throws Exception {
        long app = anRenews();
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE term_id = ?").param(fall).update();
        clock.set(java.time.Instant.parse("2027-01-20T03:00:00Z"));
        pay(code(app), ROOM_PRICE);
        assertThat(appStatus(app)).isEqualTo("ALLOCATED");
        assertThat(jdbc.sql("SELECT hold_until FROM bookings WHERE application_id = ?").param(app).query(java.time.LocalDate.class).single())
                .isEqualTo("2027-02-03");
    }

    @Test
    void renewalBedUnderMaintenanceBeforePayment_waitsForAllocation_withoutBooking() throws Exception {
        long app = anRenews();
        jdbc.sql("UPDATE bed_spaces SET status = 'MAINTENANCE' WHERE id = ?").param(bed(room, "B2")).update();

        pay(code(app), ROOM_PRICE);

        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");
        assertThat(jdbc.sql("SELECT count(*) FROM bookings WHERE application_id = ?").param(app).query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT note FROM room_applications WHERE id = ?").param(app).query(String.class).single())
                .isEqualTo("Giường cũ không còn dùng được lúc thanh toán");
    }

    // R5: TC-191
    @Test
    void moneyAfterCancellation_doesNotRestore_andIsRefundedInFull() throws Exception {
        long anId = student("SE180001", Gender.MALE);
        String an = token(anId);
        long app = id(applyNew(an, r4));
        call(an, "POST", "/me/applications/" + app + "/cancel", null).andExpect(status().isOk());

        long tx = pay(code(app), TOTAL);

        assertThat(appStatus(app)).isEqualTo("CANCELLED");
        assertThat(tx(tx)).containsEntry("result", "LATE");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("3000000");
        assertThat(heldDeposits(anId)).isZero();
    }

    @Test
    void cancellingAPartlyPaidApplication_refundsWhatWasPaid() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long app = id(applyNew(an, r4));
        long part = pay(code(app), 1_000_000);
        call(an, "POST", "/me/applications/" + app + "/cancel", null).andExpect(status().isOk());
        assertThat(invoiceOf(app)).containsEntry("status", "CANCELLED");
        assertThat(money(tx(part).get("refund_due"))).isEqualByComparingTo("1000000");
    }

    @Test
    void underpaidThenReapplyAfterTheHoldLapsed_cancelsTheOldInvoice_andRefundsItsMoney() throws Exception {
        long anId = student("SE180001", Gender.MALE);
        String an = token(anId);
        long old = id(applyNew(an, r4));
        long part = pay(code(old), 1_000_000);
        clock.set(NOW.plus(DAY.multipliedBy(2)));

        long again = id(applyNew(an, r4).andExpect(status().isCreated()));

        assertThat(invoiceOf(old)).containsEntry("status", "CANCELLED");
        assertThat(money(tx(part).get("refund_due"))).isEqualByComparingTo("1000000");
        long later = pay(code(old), 500_000); // still short, on the dead invoice
        assertThat(money(tx(later).get("refund_due"))).isEqualByComparingTo("500000");
        assertThat(invoiceOf(again)).containsEntry("status", "UNPAID");
    }

    // R5: TC-161
    @Test
    void managerCancelsAPaidApplication_refundsEverything_andReleasesTheDeposit() throws Exception {
        long app = newApplication("SE180001");
        long tx = pay(code(app), TOTAL);
        long studentId = jdbc.sql("SELECT student_id FROM room_applications WHERE id = ?").param(app).query(Long.class).single();

        call(manager, "POST", "/admin/applications/" + app + "/cancel", "{\"reason\":\"Sai đối tượng\"}")
                .andExpect(status().isOk());

        assertThat(invoiceOf(app)).containsEntry("status", "CANCELLED");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("3000000");
        assertThat(heldDeposits(studentId)).isZero();
    }

    // R5: TC-026
    @Test
    void codeIsFoundAnywhereInTheContent_caseInsensitive() throws Exception {
        jdbc.sql("SELECT setval('invoices_id_seq', 841)").query().singleRow();
        long app = newApplication("SE180001");
        assertThat(code(app)).isEqualTo("CS00000842");

        long tx = pay("MBVCB.123 cs00000842 chuyen tien", TOTAL);

        assertThat(tx(tx)).containsEntry("invoice_id", invoiceId(app)).containsEntry("result", "MATCHED");
        // The same code twice is still one code.
        long dup = pay("CS00000842 CS00000842", 1_000);
        assertThat(tx(dup)).containsEntry("invoice_id", invoiceId(app)).containsEntry("result", "OVERPAID");
    }

    /** Starts every call at the same moment, each on its own thread and transaction. */
    static <T> List<T> race(List<Callable<T>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        CountDownLatch ready = new CountDownLatch(calls.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = calls.stream().map(c -> pool.submit(() -> {
                ready.countDown();
                go.await();
                return c.call();
            })).toList();
            ready.await();
            go.countDown();
            List<T> out = new java.util.ArrayList<>();
            for (Future<T> f : futures) {
                out.add(f.get(60, TimeUnit.SECONDS));
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }

    /** Slice 18, BA 7.1 A: each transfer tells the student what became of it. */
    @Test
    void eachTransfer_tellsTheStudent() throws Exception {
        long app = newApplication("SE180001");
        pay(code(app), 1_000_000);
        pay(code(app), 2_200_000);
        pay(code(app), 50_000);

        assertThat(told()).hasSize(3);
        assertThat(told().get(0)).contains("còn thiếu", "1.000.000 ₫", "2.000.000 ₫", code(app));
        assertThat(told().get(1)).contains("Đã nhận đủ tiền", "3.000.000 ₫", "200.000 ₫");
        assertThat(told().get(2)).contains("sẽ được hoàn lại", "50.000 ₫", "đã thanh toán đủ trước đó");
    }

    @Test
    void moneyOnACancelledApplication_saysItGoesBack_andTheRefundIsTold() throws Exception {
        long app = newApplication("SE180001");
        long studentId = jdbc.sql("SELECT student_id FROM room_applications WHERE id = ?").param(app).query(Long.class).single();
        call(token(studentId), "POST", "/me/applications/" + app + "/cancel", null).andExpect(status().is2xxSuccessful());
        long tx = pay(code(app), TOTAL);
        assertThat(told()).singleElement().asString().contains("sẽ được hoàn lại", "3.000.000 ₫", "bị hủy");

        call(bearer(vn.edu.fpt.campusstay.auth.Role.DORM_MANAGER), "POST", "/admin/payments/transactions/" + tx + "/refund",
                "{\"refundedOn\":\"2026-12-09\",\"reference\":\"FT999\"}").andExpect(status().isOk());
        assertThat(told().getLast()).contains("3.000.000 ₫", "09/12/2026").doesNotContain("FT999");
    }

    /** The invoice can still read PARTIALLY_PAID here: never ask for more money on a dead application. */
    @Test
    void moneyAfterCancellingAPartlyPaidApplication_neverAsksForMore() throws Exception {
        long app = newApplication("SE180001");
        pay(code(app), 1_000_000);
        jdbc.sql("UPDATE room_applications SET status = 'CANCELLED' WHERE id = ?").param(app).update();
        pay(code(app), 500_000);
        assertThat(told().getLast()).contains("sẽ được hoàn lại", "500.000 ₫").doesNotContain("còn thiếu");
    }

    private List<String> told() {
        return jdbc.sql("SELECT title || ': ' || body FROM notifications ORDER BY id").query(String.class).list();
    }
}
