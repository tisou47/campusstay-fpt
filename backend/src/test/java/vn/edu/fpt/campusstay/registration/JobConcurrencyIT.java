package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.CountingDailyJob;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobReport;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 5 §7 test 4, on real parallel transactions against PostgreSQL. */
class JobConcurrencyIT extends PaymentTestBase {

    @Autowired JobRunner runner;
    @Autowired CountingDailyJob counter;

    @BeforeEach
    void setUp() {
        resetDeposit();
        counter.reset();
    }

    /**
     * The expiry job and a payment in full race on one lapsed application whose slot was taken meanwhile. Whoever
     * wins the row lock, the late path runs: LATE_PAYMENT_HOLD, invoice PAID, everything refunded. Never a deadlock,
     * never an error, never EXPIRED with a PAID invoice.
     */
    @Test
    void expiryJobVsWebhook_realParallel_consistent() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                clock.set(NOW);
                long type = roomType("R1_" + round, 1);
                room(buildingA, type, "9" + round, Gender.MALE);
                price(spring, type, 1_000_000);
                long app = id(applyNew(token(student("SE19%04d".formatted(round * 2), Gender.MALE)), type)
                        .andExpect(status().isCreated()));
                String code = code(app);
                clock.set(NOW.plus(Duration.ofHours(25)));
                applyNew(token(student("SE19%04d".formatted(round * 2 + 1), Gender.MALE)), type)
                        .andExpect(status().isCreated()); // the lapsed slot is taken

                CyclicBarrier start = new CyclicBarrier(2);
                Future<JobReport> job = pool.submit(() -> {
                    start.await();
                    return runner.tick(clock.instant(), true);
                });
                Future<Long> payment = pool.submit(() -> {
                    start.await();
                    return pay(code, 1_500_000);
                });
                JobReport report = job.get(30, TimeUnit.SECONDS);
                long tx = payment.get(30, TimeUnit.SECONDS);

                assertThat(report.items()).allSatisfy(i -> assertThat(i.summary()).doesNotStartWith("Lỗi"));
                assertThat(appStatus(app)).as("round " + round).isEqualTo("LATE_PAYMENT_HOLD");
                assertThat(invoiceOf(app)).containsEntry("status", "CANCELLED"); // all of it goes back (bug 27)
                assertThat(tx(tx)).containsEntry("result", "LATE");
                assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("1500000");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Review finding 1: leader L and member M both lapsed. Expiring L (L → invoice → group, then the group hand-over)
     * races M's late payment in full (M → invoice → group). Neither may die in a deadlock.
     */
    @Test
    void expireLeaderVsMemberLatePayment_noDeadlock() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 15; round++) {
                clock.set(NOW);
                long type = roomType("G4_" + round, 4);
                room(buildingA, type, "8" + round, Gender.MALE);
                price(spring, type, 1_000_000);
                String leader = token(student("SE17%04d".formatted(round * 2), Gender.MALE));
                long l = id(call(leader, "POST", "/me/applications", """
                        {"type":"NEW","roomTypeId":%d,"group":{"create":true}}""".formatted(type)).andExpect(status().isCreated()));
                String group = read(call(leader, "GET", "/me/applications", null), "$[0].group.code");
                long m = id(call(token(student("SE17%04d".formatted(round * 2 + 1), Gender.MALE)), "POST", "/me/applications", """
                        {"type":"NEW","roomTypeId":%d,"group":{"code":"%s"}}""".formatted(type, group)).andExpect(status().isCreated()));
                String code = code(m);
                clock.set(NOW.plus(Duration.ofHours(25)));

                CyclicBarrier start = new CyclicBarrier(2);
                Future<?> expire = pool.submit(() -> {
                    start.await();
                    return registration.expireLapsed(l);
                });
                Future<Long> payment = pool.submit(() -> {
                    start.await();
                    return pay(code, 1_500_000);
                });
                expire.get(30, TimeUnit.SECONDS);
                payment.get(30, TimeUnit.SECONDS);

                assertThat(appStatus(l)).as("round " + round).isEqualTo("EXPIRED");
                assertThat(appStatus(m)).as("round " + round).isEqualTo("PAID_WAITING_ALLOCATION");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoTicksAtOnce_oneSkipped_noDoubleEffect() throws Exception {
        clock.set(NOW);
        runner.tick(clock.instant(), false); // job rows start today
        counter.runs.clear();
        clock.set(NOW.plus(Duration.ofDays(3)));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        counter.blockOnce(entered, release);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<JobReport> first = pool.submit(() -> runner.tick(clock.instant(), false));
            assertThat(entered.await(20, TimeUnit.SECONDS)).isTrue();

            JobReport second = runner.tick(clock.instant(), false);
            release.countDown();

            assertThat(second.skipped()).isTrue();
            assertThat(first.get(30, TimeUnit.SECONDS).skipped()).isFalse();
        } finally {
            pool.shutdownNow();
        }
        LocalDate today = LocalDate.parse("2026-12-09");
        assertThat(counter.runs).isEqualTo(Map.of(today.plusDays(1), 1, today.plusDays(2), 1, today.plusDays(3), 1));
    }
}
