package vn.edu.fpt.campusstay.familyday;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Two requests at the same moment (spec 7). Repeated, as one round may miss the overlap. */
class FamilyDayRaceIT extends FamilyDayTestBase {

    private static final String MUM = guest("Mẹ", 1975);

    private static List<Integer> together(List<Callable<Integer>> work) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(work.size())) {
            CyclicBarrier start = new CyclicBarrier(work.size());
            List<Future<Integer>> running = new ArrayList<>();
            for (Callable<Integer> w : work) {
                running.add(pool.submit(() -> {
                    start.await();
                    return w.call();
                }));
            }
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : running) {
                codes.add(f.get());
            }
            return codes;
        }
    }

    @Test
    void theLastPlaces_goToOne() throws Exception {
        long a = living("SE180001", roomA);
        long b = living("SE180002", roomA);
        for (int i = 0; i < 5; i++) {
            long id = published();
            long slot = slot(id, 0);
            assertThat(together(List.of(() -> register(a, id, slot, MUM, MUM).andReturn().getResponse().getStatus(),
                    () -> register(b, id, slot, MUM, MUM).andReturn().getResponse().getStatus()))).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void theSameStudentTwice_registersOnce() throws Exception {
        long a = living("SE180001", roomA);
        for (int i = 0; i < 5; i++) {
            long id = published();
            assertThat(together(List.of(() -> register(a, id, slot(id, 0), MUM).andReturn().getResponse().getStatus(),
                    () -> register(a, id, slot(id, 1), MUM).andReturn().getResponse().getStatus()))).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void twoDesks_letOneGuestInOnce_andCancellingNeverMeetsAGuestInside() throws Exception {
        long a = living("SE180001", roomA);
        for (int i = 0; i < 5; i++) {
            clock.set(NOW);
            long id = published();
            register(a, id, slot(id, 0), MUM, MUM).andExpect(status().isCreated());
            List<Long> guests = jdbc.sql("""
                            SELECT g.id FROM family_day_guests g JOIN family_day_registrations r ON r.id = g.registration_id
                            WHERE r.family_day_id = ? ORDER BY g.id""").param(id).query(Long.class).list();
            clock.set(NINE);
            assertThat(together(List.of(() -> desk(guests.get(1), "check-in").andReturn().getResponse().getStatus(),
                    () -> call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Trời mưa bão lớn\"}").andReturn().getResponse().getStatus())))
                    .containsExactlyInAnyOrder(200, 409);
            if (count("SELECT count(*) FROM family_days WHERE id = ? AND cancelled_at IS NULL", id) == 1) {
                assertThat(together(List.of(() -> desk(guests.getFirst(), "check-in").andReturn().getResponse().getStatus(),
                        () -> desk(guests.getFirst(), "check-in").andReturn().getResponse().getStatus()))).containsExactlyInAnyOrder(200, 409);
            }
        }
    }
}
