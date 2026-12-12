package vn.edu.fpt.campusstay.allocation;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.registration.QuotaService;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Review findings: lock order between commit and manual assignment; inventory changes racing a commit. */
class AllocationRaceIT extends AllocationTestBase {

    @Autowired TransactionTemplate tx;
    @Autowired QuotaService quota;
    @Autowired DataSource dataSource;

    /** Commit's order is batch row → quota bucket; assignment must not take them the other way round. */
    @Test
    void manualAssign_whileACommitHoldsTheBatch_doesNotDeadlock() throws Exception {
        long r6 = roomType("R6", 6);
        long room = room(r6, "201", Gender.MALE);
        long[] members = new long[7];
        for (int i = 0; i < 7; i++) {
            members[i] = paidApp(student("SE18100" + i, Gender.MALE), r6);
        }
        group("GRP7AB", members);
        long batch = previewId();

        CountDownLatch held = new CountDownLatch(1);
        CompletableFuture<Void> commitLike = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            jdbc.sql("SELECT id FROM allocation_batches WHERE id = ? FOR UPDATE").param(batch).query(Long.class).single();
            held.countDown();
            sleep(700); // let the assignment start and take whatever it takes first
            quota.lock(spring, r6, Gender.MALE);
        }));
        assertThat(held.await(5, TimeUnit.SECONDS)).isTrue();
        postAs(manager, "/admin/applications/" + members[0] + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().isOk());
        commitLike.get(10, TimeUnit.SECONDS); // throws if PostgreSQL picked it as the deadlock victim
        assertThat(batchStatus(batch)).isEqualTo("STALE");
    }

    /** A bed sent to maintenance while the commit runs must not end up booked. */
    @Test
    void bedGoingToMaintenanceDuringCommit_isNotBooked() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        for (int i = 1; i <= 4; i++) {
            paidApp(student("SE18000" + i, Gender.MALE), r4);
        }
        long batch = previewId();
        long b4 = bed(room, "B4");

        CountDownLatch updated = new CountDownLatch(1);
        CompletableFuture<Void> staff = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            jdbc.sql("UPDATE bed_spaces SET status = 'MAINTENANCE' WHERE id = ?").param(b4).update();
            updated.countDown();
            sleep(700); // commit runs while this change is still uncommitted
        }));
        assertThat(updated.await(5, TimeUnit.SECONDS)).isTrue();
        commit(batch).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
        staff.get(10, TimeUnit.SECONDS);
        assertThat(count("SELECT count(*) FROM bookings WHERE bed_space_id = ?", b4)).isZero();
        assertThat(batchStatus(batch)).isEqualTo("STALE");
    }

    /**
     * Slice 19 load test: a read that needs a second connection while holding one hangs the whole backend as soon as
     * the pool is full of them. Here only one connection is left.
     */
    @Test
    void myRoom_needsOnlyOneConnection() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        long student = student("SE180001", Gender.MALE);
        postAs(manager, "/admin/applications/" + paidApp(student, r4) + "/assign", "{\"bedSpaceId\":" + bed(room, "B1") + "}")
                .andExpect(status().isOk());
        List<Connection> busy = new ArrayList<>();
        try {
            for (int i = 1; i < dataSource.unwrap(HikariDataSource.class).getMaximumPoolSize(); i++) {
                busy.add(dataSource.getConnection());
            }
            getAs(token(student), "/me/room").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ALLOCATED"));
        } finally {
            for (Connection c : busy) {
                c.close();
            }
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
