package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Findings of the whole-branch review, each reproduced first. */
class ReviewFixesIT extends RegistrationTestBase {

    @Autowired RegistrationService registration;
    @Autowired DataSource dataSource;

    long r4;
    long room;

    void setUpR4() {
        r4 = roomType("R4", 4);
        room = room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, 2_000_000);
    }

    String groupCode(String token) throws Exception {
        return read(call(token, "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"group":{"create":true}}""".formatted(r4)).andExpect(status().isCreated()),
                "$.group.code");
    }

    // Each wrong guess used to hold one pooled connection while asking for a second one (REQUIRES_NEW).
    @Test
    void burstOfWrongCodes_neverStarvesTheConnectionPool() throws Exception {
        setUpR4();
        List<Callable<MvcResult>> calls = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            String token = token(student("SE18%04d".formatted(i), Gender.MALE));
            calls.add(() -> call(token, "POST", "/me/applications", """
                    {"type":"NEW","roomTypeId":%d,"group":{"code":"ZZZZZZ"}}""".formatted(r4)).andReturn());
        }
        long started = System.nanoTime();

        List<MvcResult> results = ConcurrencyIT.race(calls);

        assertThat(ConcurrencyIT.codes(results, 404)).hasSize(12).containsOnly("GROUP_NOT_FOUND");
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(10));
        assertThat(jdbc.sql("SELECT count(*) FROM group_code_failures").query(Long.class).single()).isEqualTo(12);
    }

    // The leader's cancel hands leadership to X (FK check: KEY SHARE on X's student row) while X's own request holds
    // that row: the student lock must not conflict with foreign-key checks.
    @Test
    void studentLock_doesNotBlockForeignKeyChecksOnTheSameStudent() throws Exception {
        setUpR4();
        String leader = token(student("SE180001", Gender.MALE));
        long memberId = student("SE180003", Gender.MALE);
        String code = groupCode(leader);
        clock.set(NOW.plus(Duration.ofMinutes(1)));
        call(token(memberId), "POST", "/me/applications", """
                {"type":"NEW","roomTypeId":%d,"group":{"code":"%s"}}""".formatted(r4, code)).andExpect(status().isCreated());
        long leaderApp = jdbc.sql("SELECT id FROM room_applications ORDER BY id LIMIT 1").query(Long.class).single();

        try (Connection other = dataSource.getConnection()) {
            other.setAutoCommit(false);
            try (PreparedStatement lock = other.prepareStatement(
                    "SELECT id FROM students WHERE id = ? " + RegistrationService.STUDENT_ROW_LOCK)) {
                lock.setLong(1, memberId);
                lock.executeQuery();
            }
            CompletableFuture<Integer> cancel = CompletableFuture.supplyAsync(() -> {
                try {
                    return call(leader, "POST", "/me/applications/" + leaderApp + "/cancel", null).andReturn()
                            .getResponse().getStatus();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            try {
                assertThat(cancel.get(5, TimeUnit.SECONDS)).isEqualTo(200);
            } finally {
                other.rollback();
            }
        }
    }

    @Test
    void groupDeletedAfterItsCodeWasResolved_isGroupNotFound() throws Exception {
        setUpR4();
        String leader = token(student("SE180001", Gender.MALE));
        String code = groupCode(leader);
        long groupId = jdbc.sql("SELECT id FROM roommate_groups WHERE code = ?").param(code).query(Long.class).single();
        long binhId = student("SE180003", Gender.MALE);
        RegistrationService.CreateRequest join = new RegistrationService.CreateRequest(ApplicationType.NEW, r4, null,
                new RegistrationService.GroupRequest(null, code));
        long resolved = registration.resolveGroup(binhId, join.group());
        long leaderApp = jdbc.sql("SELECT id FROM room_applications").query(Long.class).single();
        call(leader, "POST", "/me/applications/" + leaderApp + "/cancel", null).andExpect(status().isOk());

        assertThatThrownBy(() -> registration.create(binhId, join, resolved))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).code()).isEqualTo("GROUP_NOT_FOUND");
        assertThat(resolved).isEqualTo(groupId);
    }

    // A pending renewal will become a booking on its bed at payment: the room must not change gender or type under it.
    @Test
    void roomWithRenewalHold_cannotChangeGenderOrType() throws Exception {
        setUpR4();
        application(student("SE180001", Gender.MALE), spring, r4, bed(room, "B2"), "PENDING_PAYMENT");

        call(manager, "PUT", "/admin/rooms/" + room, InUseIT.roomJson(r4, Gender.FEMALE))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
    }
}
