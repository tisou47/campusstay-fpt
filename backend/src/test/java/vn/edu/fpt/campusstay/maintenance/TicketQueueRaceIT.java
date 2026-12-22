package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.auth.Role;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Plan nhan-vien-theo-khu, "Review Focus": the automatic assignment at the same moment as a take, a cancel, an account
 * lock, and a manual assignment against a lock. No ticket may stay with a locked account. Repeated: one round may miss.
 */
class TicketQueueRaceIT extends TicketQueueTestBase {

    @Autowired PlatformTransactionManager transactions;

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static List<Object> together(List<Callable<Object>> work) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(work.size())) {
            CyclicBarrier start = new CyclicBarrier(work.size());
            List<Future<Object>> running = new ArrayList<>();
            for (Callable<Object> w : work) {
                running.add(pool.submit(() -> {
                    start.await();
                    return w.call();
                }));
            }
            List<Object> results = new ArrayList<>();
            for (Future<Object> f : running) {
                results.add(f.get());
            }
            return results;
        }
    }

    @Test
    void assigningWhileSomeoneTakes_theTakerKeepsIt() throws Exception {
        worker(MORNING, buildingA);
        Staff taker = worker("[]");
        for (int i = 0; i < 5; i++) {
            long id = ticket(room101, "OPEN", null, "NORMAL", NOW);
            List<Object> r = together(List.of(this::run,
                    () -> call(taker.token(), "POST", ADMIN + "/" + id + "/take", null).andReturn().getResponse().getStatus()));
            assertThat(r.get(1)).isEqualTo(200);
            assertThat(holder(id)).isEqualTo(taker.id());
            assertThat(statusOf(id)).isEqualTo("IN_PROGRESS");
        }
    }

    /**
     * Taking while an admin locks the account: the take waits on the account row, and once the lock commits it is
     * refused. The lock is held by hand here, so the take is sure to be waiting when it commits.
     */
    @Test
    void takingWhileTheAccountIsLocked_isRefused() throws Exception {
        Staff gone = worker("[]");
        long id = ticket(room101, "OPEN", null, "NORMAL", NOW);
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<Integer> taking = new TransactionTemplate(transactions).execute(tx -> {
                jdbc.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(gone.id()).query(Long.class).single();
                Future<Integer> f = pool.submit(() -> call(gone.token(), "POST", ADMIN + "/" + id + "/take", null)
                        .andReturn().getResponse().getStatus());
                for (int i = 0; i < 200 && jdbc.sql(
                        "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()")
                        .query(Long.class).single() == 0; i++) {
                    sleep(50);
                }
                jdbc.sql("UPDATE users SET enabled = FALSE WHERE id = ?").param(gone.id()).update();
                return f;
            });
            assertThat(taking.get()).isEqualTo(403);
        }
        assertThat(holder(id)).isNull();
        assertThat(statusOf(id)).isEqualTo("OPEN");
    }

    @Test
    void assigningWhileTheStudentCancels_theCancelWins() throws Exception {
        worker(MORNING, buildingA);
        for (int i = 0; i < 5; i++) {
            long id = newRequest(student);
            List<Object> r = together(List.of(this::run,
                    () -> call(token(student), "POST", ME + "/" + id + "/cancel", null).andReturn().getResponse().getStatus()));
            assertThat(r.get(1)).isEqualTo(200);
            assertThat(statusOf(id)).isEqualTo("CANCELLED");
            assertThat(notifications(student)).isZero();
        }
    }

    @Test
    void assigningWhileTheAccountIsLocked_nothingStaysWithIt() throws Exception {
        for (int i = 0; i < 5; i++) {
            Staff gone = worker(MORNING, buildingA);
            long id = ticket(room101, "OPEN", null, "NORMAL", NOW);
            List<Object> r = together(List.of(this::run,
                    () -> call(admin, "POST", "/admin/accounts/" + gone.id() + "/lock", null).andReturn().getResponse().getStatus()));
            assertThat(r.get(1)).isEqualTo(200);
            assertThat(count("SELECT count(*) FROM maintenance_requests WHERE assignee_id = ? AND status IN ('OPEN', 'IN_PROGRESS')", gone.id()))
                    .isZero();
        }
    }

    @Test
    void assigningByHandWhileTheAccountIsLocked_nothingStaysWithIt() throws Exception {
        for (int i = 0; i < 5; i++) {
            Staff gone = staffUser(Role.DORM_STAFF);
            long id = ticket(room101, "OPEN", null, "NORMAL", NOW);
            together(List.of(
                    () -> call(manager, "POST", ADMIN + "/" + id + "/assign", "{\"assigneeId\":" + gone.id() + "}").andReturn().getResponse().getStatus(),
                    () -> call(admin, "POST", "/admin/accounts/" + gone.id() + "/lock", null).andReturn().getResponse().getStatus()));
            assertThat(count("SELECT count(*) FROM maintenance_requests WHERE assignee_id = ? AND status IN ('OPEN', 'IN_PROGRESS')", gone.id()))
                    .isZero();
        }
    }
}
