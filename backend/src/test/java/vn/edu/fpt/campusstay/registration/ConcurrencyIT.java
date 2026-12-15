package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec tests 1–2: real parallel requests, each its own transaction on the Testcontainers PostgreSQL. */
public class ConcurrencyIT extends RegistrationTestBase {

    /** Starts every call at the same moment on its own thread; returns the results in call order. */
    public static List<MvcResult> race(List<Callable<MvcResult>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        CountDownLatch ready = new CountDownLatch(calls.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (Callable<MvcResult> call : calls) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return call.call();
                }));
            }
            ready.await();
            go.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    static long countStatus(List<MvcResult> results, int status) {
        return results.stream().filter(r -> r.getResponse().getStatus() == status).count();
    }

    static List<String> codes(List<MvcResult> results, int status) throws Exception {
        List<String> codes = new ArrayList<>();
        for (MvcResult r : results) {
            if (r.getResponse().getStatus() == status) {
                codes.add(com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.code"));
            }
        }
        return codes;
    }

    // R5: TC-019
    @Test
    void twentyStudents_fiveSlots_exactlyFiveWin() throws Exception {
        long type = roomType("R5", 5);
        room(buildingA, type, "101", Gender.MALE);
        price(spring, type, 2_000_000);
        List<Callable<MvcResult>> calls = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            String token = token(student("SE18%04d".formatted(i), Gender.MALE));
            calls.add(() -> applyNew(token, type).andReturn());
        }

        List<MvcResult> results = race(calls);

        assertThat(countStatus(results, 201)).isEqualTo(5);
        assertThat(codes(results, 409)).hasSize(15).containsOnly("QUOTA_EXHAUSTED");
        assertThat(jdbc.sql("SELECT count(*) FROM room_applications WHERE status = 'PENDING_PAYMENT'")
                .query(Long.class).single()).isEqualTo(5);
        assertThat(adminRemaining(spring, type, Gender.MALE)).isZero();
    }

    // R5: TC-165
    @Test
    void sameStudentFiveTimes_oneApplication_noServerError() throws Exception {
        long type = roomType("R5", 5);
        room(buildingA, type, "101", Gender.MALE);
        price(spring, type, 2_000_000);
        String token = token(student("SE180001", Gender.MALE));
        List<Callable<MvcResult>> calls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            calls.add(() -> applyNew(token, type).andReturn());
        }

        List<MvcResult> results = race(calls);

        assertThat(countStatus(results, 500)).isZero();
        assertThat(countStatus(results, 201)).isEqualTo(1);
        assertThat(codes(results, 409)).hasSize(4).containsOnly("ALREADY_APPLIED");
        assertThat(jdbc.sql("SELECT count(*) FROM room_applications").query(Long.class).single()).isEqualTo(1);
        assertThat(remaining(token, type, Gender.MALE)).isEqualTo(4);
    }
}
