package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Real parallel transactions: no money twice, no deadlock, no lost place. */
class PaymentReportConcurrencyIT extends PaymentTestBase {

    static final long TOTAL = 1_000_000;

    @Autowired JobRunner runner;

    String accountant;

    @BeforeEach
    void setUp() {
        resetDeposit();
        accountant = bearer(Role.ACCOUNTANT);
    }

    record Case(String student, long app, long invoice, String code) {}

    Case fresh(int n) throws Exception {
        clock.set(NOW);
        long type = roomType("R1_" + n, 1);
        room(buildingA, type, "9" + n, Gender.MALE);
        price(spring, type, TOTAL);
        String student = token(student("SE19%04d".formatted(n), Gender.MALE));
        long app = id(applyNew(student, type).andExpect(status().isCreated()));
        return new Case(student, app, invoiceId(app), code(app));
    }

    int report(Case c) throws Exception {
        return call(c.student(), "POST", "/me/invoices/" + c.invoice() + "/payment-report", """
                {"amount":%d,"transferredOn":"2026-12-09"}""".formatted(TOTAL)).andReturn().getResponse().getStatus();
    }

    long reportId(Case c) {
        return jdbc.sql("SELECT id FROM payment_reports WHERE invoice_id = ? AND status = 'WAITING'").param(c.invoice()).query(Long.class).single();
    }

    int decide(long id, String what, String body) throws Exception {
        return call(accountant, "POST", "/admin/payment-reports/" + id + "/" + what, body).andReturn().getResponse().getStatus();
    }

    static List<Object> together(List<Callable<?>> work) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(work.size())) {
            CyclicBarrier start = new CyclicBarrier(work.size());
            List<Future<?>> running = new ArrayList<>();
            for (Callable<?> w : work) {
                running.add(pool.submit(() -> {
                    start.await();
                    return w.call();
                }));
            }
            List<Object> out = new ArrayList<>();
            for (Future<?> f : running) {
                out.add(f.get(30, TimeUnit.SECONDS));
            }
            return out;
        }
    }

    @Test
    void sepayAndTheAccountant_sameTransfer_countsOnce() throws Exception {
        for (int n = 0; n < 10; n++) {
            Case c = fresh(n);
            report(c);
            long id = reportId(c);
            String ref = "FT" + n;
            List<Object> out = together(List.of(
                    () -> decide(id, "record", "{\"reference\":\"%s\",\"amount\":%d,\"receivedOn\":\"2026-12-09\"}".formatted(ref, TOTAL)),
                    () -> payments.receive("SEPAY", ref, BigDecimal.valueOf(TOTAL), "SEVQR " + c.code(), clock.instant(),
                            "{\"referenceCode\":\"" + ref + "\"}")));
            assertThat(out.getFirst()).isIn(200, 409);
            assertThat(money(invoiceOf(c.app()).get("paid_amount"))).isEqualByComparingTo("1000000");
            assertThat(jdbc.sql("SELECT count(*) FROM payment_transactions WHERE invoice_id = ?").param(c.invoice())
                    .query(Long.class).single()).isEqualTo(1);
            assertThat(appStatus(c.app())).isEqualTo("PAID_WAITING_ALLOCATION");
        }
    }

    @Test
    void twoReportsAtOnce_oneIsKept() throws Exception {
        for (int n = 0; n < 5; n++) {
            Case c = fresh(n);
            assertThat(together(List.of(() -> report(c), () -> report(c)))).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void rejectAndMoneyAtOnce_theMoneyAlwaysCounts() throws Exception {
        for (int n = 0; n < 10; n++) {
            Case c = fresh(n);
            report(c);
            long id = reportId(c);
            List<Object> out = together(List.of(() -> decide(id, "reject", "{\"reason\":\"Không thấy trên sao kê\"}"), () -> pay(c.code(), TOTAL)));
            assertThat(out.getFirst()).isIn(204, 409);
            assertThat(appStatus(c.app())).isEqualTo("PAID_WAITING_ALLOCATION");
        }
    }

    /** At the very deadline a report no longer holds the place: whichever comes first, it expires and the report waits. */
    @Test
    void reportAndTheExpiryJobAtOnce_neverErrors() throws Exception {
        for (int n = 0; n < 5; n++) {
            Case c = fresh(n);
            clock.set(NOW.plus(Duration.ofHours(24)));
            List<Object> out = together(List.of(() -> report(c), () -> runner.tick(clock.instant(), true)));
            assertThat(out.getFirst()).isEqualTo(201);
            assertThat(appStatus(c.app())).isEqualTo("EXPIRED");
            assertThat(reportId(c)).isPositive();
        }
    }
}
