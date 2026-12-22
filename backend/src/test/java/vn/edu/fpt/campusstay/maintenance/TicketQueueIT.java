package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.auth.Role;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec nhan-vien-theo-khu 5.3, 5.4, 5.6 and plan decisions 4–8. The clock is Wednesday 09/12/2026 10:00 in Vietnam; the
 * morning shift (Wednesday 08:00–16:00) is on, the afternoon one (14:00–22:00) not yet.
 */
class TicketQueueIT extends TicketQueueTestBase {

    @Test
    void aWaitingTicket_goesToWhoeverIsOnDutyInItsBuilding_butStaysOpen_andTheStudentSeesNothingOfIt() throws Exception {
        Staff on = worker(MORNING, buildingA);
        worker(AFTERNOON, buildingA); // not yet on duty
        worker(MORNING, buildingB); // another building
        long id = newRequest(student);
        assertThat(run()).isEqualTo(1);
        assertThat(holder(id)).isEqualTo(on.id());
        assertThat(statusOf(id)).isEqualTo("OPEN");
        assertThat(notifications(student)).isZero();
        assertThat(kinds(id)).containsExactly("CREATED", "AUTO_ASSIGNED");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'MAINTENANCE_AUTO_ASSIGNED' AND actor_id IS NULL")).isEqualTo(1);
        assertThat(run()).isZero(); // already held

        call(token(student), "GET", ME + "/" + id, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.assigneeId").value(nullValue()))
                .andExpect(jsonPath("$.request.assigneeEmail").value(nullValue()))
                .andExpect(jsonPath("$.events[*].kind", contains("CREATED")));
        call(token(student), "GET", ME, null).andExpect(jsonPath("$[0].assigneeId").value(nullValue()));
        call(on.token(), "GET", ADMIN + "/" + id, null).andExpect(jsonPath("$.request.assigneeId").value(on.id()))
                .andExpect(jsonPath("$.events[1].kind").value("AUTO_ASSIGNED"))
                .andExpect(jsonPath("$.events[1].actorLabel").value("Hệ thống"))
                .andExpect(jsonPath("$.actions", hasItem("TAKE")));
        // Still the student's to cancel.
        call(token(student), "POST", ME + "/" + id + "/cancel", null).andExpect(status().isOk());
        assertThat(statusOf(id)).isEqualTo("CANCELLED");
    }

    @Test
    void nobodyOnDuty_theTicketWaits_andGoesOutWhenTheShiftStarts() throws Exception {
        Staff later = worker(AFTERNOON, buildingA);
        long id = newRequest(student);
        assertThat(run()).isZero();
        assertThat(holder(id)).isNull();
        clock.set(Instant.parse("2026-12-09T07:00:00Z")); // 14:00, on the minute
        assertThat(run()).isEqualTo(1);
        assertThat(holder(id)).isEqualTo(later.id());
    }

    @Test
    void aBuildingWithNobody_worksAsBefore() throws Exception {
        worker(MORNING, buildingB);
        long id = newRequest(student);
        assertThat(run()).isZero();
        assertThat(holder(id)).isNull();
    }

    @Test
    void urgentFirst_thenOldest_eachToWhoeverHoldsFewest_thenTheLowestId() throws Exception {
        Staff first = worker(MORNING, buildingA);
        Staff second = worker(MORNING, buildingA);
        ticket(room101, "IN_PROGRESS", second.id(), "NORMAL", NOW.minusSeconds(9000)); // second already holds one
        long old = ticket(room101, "OPEN", null, "NORMAL", NOW.minusSeconds(7200));
        long urgent = ticket(room101, "OPEN", null, "URGENT", NOW.minusSeconds(60));
        long newer = ticket(room101, "OPEN", null, "NORMAL", NOW.minusSeconds(3600));
        assertThat(run()).isEqualTo(3);
        assertThat(holder(urgent)).isEqualTo(first.id()); // 0 against 1
        assertThat(holder(old)).isEqualTo(first.id()); // 1 against 1: the lower id
        assertThat(holder(newer)).isEqualTo(second.id()); // 2 against 1
        // A held ticket is never moved between shifts (5.3.7).
        clock.set(Instant.parse("2026-12-09T10:00:00Z"));
        worker(AFTERNOON, buildingA);
        assertThat(run()).isZero();
        assertThat(holder(urgent)).isEqualTo(first.id());
    }

    @Test
    void takingAnAssignedTicket_startsIt_andTellsTheStudentOnce_whoeverTakesIt() throws Exception {
        Staff on = worker(MORNING, buildingA);
        Staff other = worker("[]");
        long id = newRequest(student);
        run();
        call(other.token(), "POST", ADMIN + "/" + id + "/take", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.request.assigneeId").value(other.id()));
        assertThat(notifications(student)).isEqualTo(1);
        long mine = newRequest(student);
        run();
        assertThat(holder(mine)).isEqualTo(on.id());
        call(on.token(), "POST", ADMIN + "/" + mine + "/take", null).andExpect(status().isOk());
        assertThat(notifications(student)).isEqualTo(2);
    }

    @Test
    void lockingAnAccount_sendsItsUnfinishedTicketsBackToTheQueue() throws Exception {
        Staff gone = worker(MORNING, buildingA);
        long open = ticket(room101, "OPEN", gone.id(), "NORMAL", NOW);
        long working = ticket(room101, "IN_PROGRESS", gone.id(), "NORMAL", NOW);
        long fixed = ticket(room101, "RESOLVED", gone.id(), "NORMAL", NOW);
        call(admin, "POST", "/admin/accounts/" + gone.id() + "/lock", null).andExpect(status().isOk());
        for (long t : new long[]{open, working}) {
            assertThat(holder(t)).isNull();
            assertThat(statusOf(t)).isEqualTo("OPEN");
            assertThat(kinds(t)).containsExactly("RELEASED");
        }
        assertThat(holder(fixed)).isEqualTo(gone.id());
        assertThat(notifications(student)).isZero();
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'MAINTENANCE_RELEASED'")).isEqualTo(2);
        // Buildings and shifts stay for an unlock (decision 6), but a locked account is never picked.
        assertThat(count("SELECT count(*) FROM staff_buildings WHERE user_id = ?", gone.id())).isEqualTo(1);
        assertThat(run()).isZero();
        Staff next = worker(MORNING, buildingA);
        assertThat(run()).isEqualTo(2);
        assertThat(holder(open)).isEqualTo(next.id());
    }

    @Test
    void losingBothDormRoles_releases_keepingOneDoesNot() throws Exception {
        Staff s = worker(MORNING, buildingA);
        long t = ticket(room101, "IN_PROGRESS", s.id(), "NORMAL", NOW);
        call(admin, "PATCH", "/admin/accounts/" + s.id(), "{\"roles\":[\"DORM_MANAGER\"]}").andExpect(status().isOk());
        assertThat(holder(t)).isEqualTo(s.id());
        call(admin, "PATCH", "/admin/accounts/" + s.id(), "{\"roles\":[\"ACCOUNTANT\"]}").andExpect(status().isOk());
        assertThat(holder(t)).isNull();
        assertThat(statusOf(t)).isEqualTo("OPEN");
    }

    @Test
    void leavingABuilding_releasesThatBuildingsTicketsOnly() throws Exception {
        Staff s = worker(MORNING, buildingA, buildingB);
        long here = ticket(room101, "IN_PROGRESS", s.id(), "NORMAL", NOW);
        long there = ticket(roomB, "IN_PROGRESS", s.id(), "NORMAL", NOW);
        call(manager, "PUT", STAFFING + "/" + s.id() + "/buildings", "{\"buildingIds\":[" + buildingB + "]}").andExpect(status().isNoContent());
        assertThat(holder(here)).isNull();
        assertThat(holder(there)).isEqualTo(s.id());
        assertThat(kinds(here)).containsExactly("RELEASED");
    }

    @Test
    void transferring_movesEveryUnfinishedTicket_keepingItsStatus_orSendsThemAllBack() throws Exception {
        Staff from = worker(MORNING, buildingA);
        Staff to = worker("[]");
        long open = ticket(room101, "OPEN", from.id(), "NORMAL", NOW);
        long working = ticket(room101, "IN_PROGRESS", from.id(), "NORMAL", NOW);
        long fixed = ticket(room101, "RESOLVED", from.id(), "NORMAL", NOW);
        transfer(staff, from.id(), to.id()).andExpect(status().isForbidden());
        transfer(manager, from.id(), from.id()).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_ASSIGNEE"));
        transfer(manager, from.id(), staffUser(Role.ACCOUNTANT).id()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ASSIGNEE"));
        transfer(manager, staffUser(Role.ACCOUNTANT).id(), to.id()).andExpect(status().isNotFound());
        transfer(manager, from.id(), to.id()).andExpect(status().isOk()).andExpect(jsonPath("$.moved").value(2));
        assertThat(holder(open)).isEqualTo(to.id());
        assertThat(statusOf(open)).isEqualTo("OPEN");
        assertThat(holder(working)).isEqualTo(to.id());
        assertThat(statusOf(working)).isEqualTo("IN_PROGRESS");
        assertThat(holder(fixed)).isEqualTo(from.id());
        assertThat(kinds(working)).containsExactly("ASSIGNED");
        assertThat(notifications(student)).isZero();
        // Who holds an OPEN ticket is not the student's business (decision 4), the transfer line included.
        call(token(student), "GET", ME + "/" + open, null).andExpect(jsonPath("$.events").isEmpty());
        call(token(student), "GET", ME + "/" + working, null).andExpect(jsonPath("$.events[*].kind", contains("ASSIGNED")));

        // From a locked account too, back to the queue.
        jdbc.sql("UPDATE users SET enabled = FALSE WHERE id = ?").param(to.id()).update();
        transfer(manager, to.id(), null).andExpect(status().isOk()).andExpect(jsonPath("$.moved").value(2));
        assertThat(holder(open)).isNull();
        assertThat(statusOf(working)).isEqualTo("OPEN");
        transfer(manager, from.id(), to.id()).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_ASSIGNEE"));
    }

    @Test
    void notFixedAfterAll_goesBackToTheHolder_onlyIfTheyStillWork() throws Exception {
        Staff left = worker(MORNING, buildingA);
        long id = newRequest(student);
        jdbc.sql("UPDATE maintenance_requests SET status = 'RESOLVED', assignee_id = ? WHERE id = ?").params(left.id(), id).update();
        // Left the building but still works: back to them.
        call(manager, "PUT", STAFFING + "/" + left.id() + "/buildings", "{\"buildingIds\":[]}").andExpect(status().isNoContent());
        call(token(student), "POST", ME + "/" + id + "/reopen", "{\"reason\":\"Vẫn rò\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("IN_PROGRESS"));
        assertThat(holder(id)).isEqualTo(left.id());

        jdbc.sql("UPDATE maintenance_requests SET status = 'RESOLVED' WHERE id = ?").param(id).update();
        jdbc.sql("UPDATE users SET enabled = FALSE WHERE id = ?").param(left.id()).update();
        call(token(student), "POST", ME + "/" + id + "/reopen", "{\"reason\":\"Vẫn rò\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("OPEN"))
                .andExpect(jsonPath("$.request.assigneeId").value(nullValue()))
                .andExpect(jsonPath("$.events[*].kind", not(hasItem("RELEASED"))));
        assertThat(holder(id)).isNull();
        assertThat(kinds(id)).containsSubsequence("REOPENED", "RELEASED");
    }

    @Test
    void aRoomCheckFindingItBrokenAgain_alsoSkipsAHolderWhoLeft() throws Exception {
        Staff gone = worker(MORNING, buildingA);
        long desk = asset(room101, "B1", "DESK");
        long id = ticket(room101, "RESOLVED", gone.id(), "NORMAL", NOW);
        jdbc.sql("UPDATE maintenance_requests SET asset_id = ? WHERE id = ?").params(desk, id).update();
        call(admin, "PATCH", "/admin/accounts/" + gone.id(), "{\"roles\":[\"ACCOUNTANT\"]}").andExpect(status().isOk());
        service.reopenOrOpenByStaff(room101, desk, 1, "Vẫn gãy");
        assertThat(statusOf(id)).isEqualTo("OPEN");
        assertThat(holder(id)).isNull();
        assertThat(kinds(id)).containsSubsequence("REOPENED", "RELEASED");
    }

    @Test
    void myTicketsAndMyBuildings_filterTheLists_andTheDashboardCountsMine() throws Exception {
        Staff me = worker(MORNING, buildingB);
        long mine = ticket(roomB, "IN_PROGRESS", me.id(), "NORMAL", NOW);
        ticket(roomB, "OPEN", null, "NORMAL", NOW);
        ticket(room101, "OPEN", null, "NORMAL", NOW);
        ticket(room101, "RESOLVED", me.id(), "NORMAL", NOW);
        call(me.token(), "GET", ADMIN + "?mine=true", null).andExpect(jsonPath("$.total").value(1)); // what the dashboard counts
        call(me.token(), "GET", ADMIN + "?mine=true&status=RESOLVED", null).andExpect(jsonPath("$.total").value(1));
        call(me.token(), "GET", ADMIN + "?mine=true&status=IN_PROGRESS", null).andExpect(jsonPath("$.items[*].id", contains((int) mine)));
        call(me.token(), "GET", ADMIN + "?myBuildings=true", null).andExpect(jsonPath("$.total").value(2));
        call(me.token(), "GET", ADMIN, null).andExpect(jsonPath("$.total").value(4));
        // Nobody's buildings: no filter.
        call(staff, "GET", ADMIN + "?myBuildings=true", null).andExpect(jsonPath("$.total").value(4));

        long taskB = jdbc.sql("INSERT INTO staff_tasks (type, room_id, due_at, created_at) VALUES ('ROOM_CHECK', ?, ?, ?) RETURNING id")
                .params(roomB, ts(NOW), ts(NOW)).query(Long.class).single();
        jdbc.sql("INSERT INTO staff_tasks (type, room_id, due_at, created_at) VALUES ('ROOM_CHECK', ?, ?, ?)")
                .params(room101, ts(NOW), ts(NOW)).update();
        call(me.token(), "GET", "/admin/tasks?myBuildings=true", null).andExpect(jsonPath("$[*].id", contains((int) taskB)));
        call(staff, "GET", "/admin/tasks?myBuildings=true", null).andExpect(jsonPath("$.length()").value(2));

        call(me.token(), "GET", "/dashboard/todo", null)
                .andExpect(jsonPath("$[?(@.key == 'MY_TICKETS')].count", contains(1)))
                .andExpect(jsonPath("$[?(@.key == 'MY_TICKETS')].label", contains("Phiếu sửa chữa giao cho bạn")))
                .andExpect(jsonPath("$[?(@.key == 'MY_TICKETS')].link", contains("/maintenance?mine=true")));
        call(accountant, "GET", "/dashboard/todo", null).andExpect(jsonPath("$[?(@.key == 'MY_TICKETS')]").isEmpty());
    }
}
