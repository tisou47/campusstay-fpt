package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.auth.Role;

import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminMaintenanceIT extends MaintenanceTestBase {

    @Autowired TransactionTemplate tx;

    private String path(long id, String action) {
        return ADMIN + "/" + id + "/" + action;
    }

    @Test
    void listsUrgentFirstAndFilters() throws Exception {
        long a = livingStudent("SE190001", room101);
        long normal = newRequest(a, body("ELECTRICAL", "NORMAL", List.of()));
        clock.set(NOW.plusSeconds(60));
        long urgent = newRequest(a, body("PLUMBING", "URGENT", List.of()));

        call(staff, "GET", ADMIN, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").value(urgent))
                .andExpect(jsonPath("$.items[1].id").value(normal));
        call(staff, "GET", ADMIN + "?category=PLUMBING", null)
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].id").value(urgent));
        call(staff, "GET", ADMIN + "?status=CLOSED", null).andExpect(jsonPath("$.items", empty()));
        call(staff, "GET", ADMIN + "?buildingId=" + buildingA + "&urgency=NORMAL", null)
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].id").value(normal));
    }

    @Test
    void accountantForbidden() throws Exception {
        long id = newRequest(livingStudent("SE190002", room101));
        call(accountant, "GET", ADMIN, null).andExpect(status().isForbidden());
        call(accountant, "GET", ADMIN + "/" + id, null).andExpect(status().isForbidden());
        call(accountant, "POST", path(id, "take"), null).andExpect(status().isForbidden());
    }

    @Test
    void staffTakesOpen() throws Exception {
        long a = livingStudent("SE190003", room101);
        long id = newRequest(a);
        Staff s = staffUser(Role.DORM_STAFF);

        call(s.token(), "POST", path(id, "take"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.request.assigneeId").value(s.id()))
                .andExpect(jsonPath("$.events[1].kind").value("TAKEN"));
        assertThat(notifications(a)).isEqualTo(1);
    }

    @Test
    void secondTakeLoses() throws Exception {
        long id = newRequest(livingStudent("SE190004", room101));
        call(staffUser(Role.DORM_STAFF).token(), "POST", path(id, "take"), null).andExpect(status().isOk());
        call(staffUser(Role.DORM_STAFF).token(), "POST", path(id, "take"), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    @Test
    void managerAssignsAndReassigns() throws Exception {
        long a = livingStudent("SE190005", room101);
        long id = newRequest(a);
        Staff first = staffUser(Role.DORM_STAFF);
        Staff second = staffUser(Role.DORM_STAFF);

        call(manager, "POST", path(id, "assign"), "{\"assigneeId\":" + first.id() + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.request.assigneeId").value(first.id()));
        call(manager, "POST", path(id, "assign"), "{\"assigneeId\":" + second.id() + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.request.assigneeId").value(second.id()));
        assertThat(notifications(a)).isEqualTo(2);

        call(staff, "POST", path(id, "assign"), "{\"assigneeId\":" + first.id() + "}").andExpect(status().isForbidden());
        Staff acc = staffUser(Role.ACCOUNTANT);
        call(manager, "POST", path(id, "assign"), "{\"assigneeId\":" + acc.id() + "}").andExpect(status().isBadRequest());
        long studentUser = count("SELECT id FROM users WHERE student_id = ?", a);
        call(manager, "POST", path(id, "assign"), "{\"assigneeId\":" + studentUser + "}").andExpect(status().isBadRequest());
        call(manager, "GET", ADMIN + "/assignees", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + first.id() + ")]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.id == " + acc.id() + ")]", empty()));
        call(staff, "GET", ADMIN + "/assignees", null).andExpect(status().isForbidden());
    }

    @Test
    void onlyHolderOrManagerResolves() throws Exception {
        long a = livingStudent("SE190006", room101);
        long id = newRequest(a);
        Staff holder = staffUser(Role.DORM_STAFF);
        call(holder.token(), "POST", path(id, "take"), null).andExpect(status().isOk());

        call(staff, "POST", path(id, "resolve"), "{\"note\":\"Đã thay vòi\"}").andExpect(status().isForbidden());
        call(holder.token(), "POST", path(id, "resolve"), "{\"note\":\"\"}").andExpect(status().isBadRequest());
        call(holder.token(), "POST", path(id, "resolve"), "{\"note\":\"Đã thay vòi\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("RESOLVED"))
                .andExpect(jsonPath("$.events[2].kind").value("RESOLVED"))
                .andExpect(jsonPath("$.events[2].note").value("Đã thay vòi"));
        Timestamp resolved = jdbc.sql("SELECT resolved_at FROM maintenance_requests WHERE id = ?").param(id).query(Timestamp.class).single();
        Timestamp confirmBy = jdbc.sql("SELECT confirm_by FROM maintenance_requests WHERE id = ?").param(id).query(Timestamp.class).single();
        assertThat(Duration.between(resolved.toInstant(), confirmBy.toInstant())).isEqualTo(Duration.ofDays(3));
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title LIKE '%SC-000001%'", a)).isEqualTo(2);

        call(manager, "POST", path(id, "resolve"), "{\"note\":\"lần hai\"}").andExpect(status().isConflict());
    }

    @Test
    void managerResolvesAnyInProgress() throws Exception {
        long id = newRequest(livingStudent("SE190010", room101));
        call(staffUser(Role.DORM_STAFF).token(), "POST", path(id, "take"), null).andExpect(status().isOk());
        call(manager, "POST", path(id, "resolve"), "{\"note\":\"Quản lý tự sửa\"}").andExpect(status().isOk());
        assertThat(statusOf(id)).isEqualTo("RESOLVED");
    }

    @Test
    void notesByAnyStaffWhileNotClosed() throws Exception {
        long id = newRequest(livingStudent("SE190011", room101));
        call(staff, "POST", path(id, "notes"), "{\"note\":\"Đã gọi điện hẹn giờ\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.events[1].kind").value("NOTE"));
        call(staff, "POST", path(id, "notes"), "{\"note\":\" \"}").andExpect(status().isBadRequest());
        jdbc.sql("UPDATE maintenance_requests SET status = 'CLOSED' WHERE id = ?").param(id).update();
        call(staff, "POST", path(id, "notes"), "{\"note\":\"muộn\"}").andExpect(status().isConflict());
    }

    @Test
    void managerCancelsWithReason() throws Exception {
        long a = livingStudent("SE190007", room101);
        long id = newRequest(a);
        call(manager, "POST", path(id, "cancel"), "{\"reason\":\"\"}").andExpect(status().isBadRequest());
        call(staff, "POST", path(id, "cancel"), "{\"reason\":\"Trùng phiếu\"}").andExpect(status().isForbidden());
        call(manager, "POST", path(id, "cancel"), "{\"reason\":\"Trùng phiếu\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("CANCELLED"));
        assertThat(jdbc.sql("SELECT cancel_reason FROM maintenance_requests WHERE id = ?").param(id).query(String.class).single())
                .isEqualTo("Trùng phiếu");
        assertThat(notifications(a)).isEqualTo(1);

        long closed = newRequest(a);
        jdbc.sql("UPDATE maintenance_requests SET status = 'CLOSED' WHERE id = ?").param(closed).update();
        call(manager, "POST", path(closed, "cancel"), "{\"reason\":\"x\"}").andExpect(status().isConflict());
    }

    @Test
    void detailActionsByRole() throws Exception {
        long id = newRequest(livingStudent("SE190008", room101));
        call(staff, "GET", ADMIN + "/" + id, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.actions", containsInAnyOrder("TAKE", "NOTE")));
        call(manager, "GET", ADMIN + "/" + id, null)
                .andExpect(jsonPath("$.actions", containsInAnyOrder("TAKE", "ASSIGN", "NOTE", "CANCEL")));

        Staff holder = staffUser(Role.DORM_STAFF);
        call(holder.token(), "POST", path(id, "take"), null).andExpect(status().isOk());
        call(holder.token(), "GET", ADMIN + "/" + id, null)
                .andExpect(jsonPath("$.actions", containsInAnyOrder("NOTE", "RESOLVE")));
        call(staff, "GET", ADMIN + "/" + id, null).andExpect(jsonPath("$.actions", containsInAnyOrder("NOTE")));
        call(manager, "GET", ADMIN + "/" + id, null)
                .andExpect(jsonPath("$.actions", containsInAnyOrder("ASSIGN", "NOTE", "RESOLVE", "CANCEL")));
    }

    @Test
    void auditsEachStaffChange() throws Exception {
        long id = newRequest(livingStudent("SE190009", room101));
        Staff holder = staffUser(Role.DORM_STAFF);
        call(holder.token(), "POST", path(id, "take"), null).andExpect(status().isOk());
        call(holder.token(), "POST", path(id, "resolve"), "{\"note\":\"xong\"}").andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE target_type = 'MAINTENANCE' ORDER BY id").query(String.class).list())
                .containsExactly("MAINTENANCE_CREATED", "MAINTENANCE_TAKEN", "MAINTENANCE_RESOLVED");
    }

    @Test
    void resolveByOldHolderLosesToConcurrentReassignment() throws Exception {
        long id = newRequest(livingStudent("SE190030", room101));
        Staff holder = staffUser(Role.DORM_STAFF);
        Staff next = staffUser(Role.DORM_STAFF);
        call(holder.token(), "POST", path(id, "take"), null).andExpect(status().isOk());

        // The manager's reassignment holds the row while the old holder presses "Đã sửa xong".
        CompletableFuture<Integer> resolve = tx.execute(s -> {
            jdbc.sql("UPDATE maintenance_requests SET assignee_id = ? WHERE id = ?").params(next.id(), id).update();
            CompletableFuture<Integer> f = CompletableFuture.supplyAsync(() -> {
                try {
                    return call(holder.token(), "POST", path(id, "resolve"), "{\"note\":\"xong\"}").andReturn().getResponse().getStatus();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            try {
                Thread.sleep(700);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return f;
        });

        assertThat(resolve.get(20, TimeUnit.SECONDS)).isEqualTo(403);
        assertThat(statusOf(id)).isEqualTo("IN_PROGRESS");
    }

    @Test
    void reassigningToTheHolderChangesNothing() throws Exception {
        long a = livingStudent("SE190031", room101);
        long id = newRequest(a);
        Staff first = staffUser(Role.DORM_STAFF);
        call(manager, "POST", path(id, "assign"), "{\"assigneeId\":" + first.id() + "}").andExpect(status().isOk());
        call(manager, "POST", path(id, "assign"), "{\"assigneeId\":" + first.id() + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.assigneeId").value(first.id()));

        assertThat(notifications(a)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM maintenance_request_events WHERE request_id = ? AND kind = 'ASSIGNED'", id)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'MAINTENANCE_ASSIGNED'")).isEqualTo(1);
    }
}
