package vn.edu.fpt.campusstay.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 15 spec 6.1, 6.3. */
class AuditApiIT extends OperationsTestBase {

    static final String LOG = "/admin/audit-log";

    @Autowired AuditService audit;
    @Autowired TransactionTemplate tx;

    void write(Long userId, String action, AuditTarget target, Object after, String reason) {
        if (userId != null) {
            Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(userId.toString()).build();
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, null, "ROLE_DORM_STAFF"));
        }
        try {
            tx.executeWithoutResult(s -> audit.record(action, target, null, after, reason));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    void tamper(String sql) {
        jdbc.sql("ALTER TABLE audit_log DISABLE TRIGGER USER").update();
        jdbc.sql(sql).update();
        jdbc.sql("ALTER TABLE audit_log ENABLE TRIGGER USER").update();
    }

    List<Integer> ids(String query) throws Exception {
        return read(call(manager, "GET", LOG + query, null).andExpect(status().isOk()), "$.items[*].id");
    }

    // R5: TC-125
    @Test
    void permissions() throws Exception {
        for (String t : new String[] {manager, bearer(Role.SUPER_ADMIN)}) {
            call(t, "GET", LOG, null).andExpect(status().isOk());
            call(t, "GET", LOG + "/check", null).andExpect(status().is2xxSuccessful());
            call(t, "POST", LOG + "/check", null).andExpect(status().isOk());
        }
        for (String t : new String[] {staff, accountant, bearer(Role.STUDENT)}) {
            call(t, "GET", LOG, null).andExpect(status().isForbidden());
            call(t, "GET", LOG + "/check", null).andExpect(status().isForbidden());
            call(t, "POST", LOG + "/check", null).andExpect(status().isForbidden());
        }
        call(null, "GET", LOG, null).andExpect(status().isUnauthorized());
        call(null, "POST", LOG + "/check", null).andExpect(status().isUnauthorized());
    }

    @Test
    void noWriteEndpoints() throws Exception {
        call(manager, "PUT", LOG, "{}").andExpect(status().isMethodNotAllowed());
        call(manager, "DELETE", LOG, null).andExpect(status().isMethodNotAllowed());
        call(manager, "POST", LOG, "{}").andExpect(status().isMethodNotAllowed());
    }

    @Test
    void filters() throws Exception {
        write(null, "A", AuditTarget.booking(1), null, null);
        write(null, "B", AuditTarget.booking(2), null, null);
        write(null, "B", AuditTarget.room(1), null, null);
        assertThat(ids("")).containsExactly(3, 2, 1);
        assertThat(ids("?action=B")).containsExactly(3, 2);
        assertThat(ids("?targetType=BOOKING")).containsExactly(2, 1);
        assertThat(ids("?targetId=1")).containsExactly(3, 1);
        assertThat(ids("?action=B&targetType=ROOM&targetId=1")).containsExactly(3);
        assertThat(ids("?id=2")).containsExactly(2);
        assertThat(ids("?action=NONE")).isEmpty();
    }

    @Test
    void dateFilterIsVietnamDaysInclusive() throws Exception {
        for (int i = 1; i <= 4; i++) {
            write(null, "A", AuditTarget.booking(i), null, null);
        }
        tamper("""
                UPDATE audit_log SET occurred_at = CASE id WHEN 1 THEN timestamptz '2026-12-09 16:59:59Z'
                    WHEN 2 THEN timestamptz '2026-12-09 17:00:00Z' WHEN 3 THEN timestamptz '2026-12-10 16:59:59Z'
                    ELSE timestamptz '2026-12-10 17:00:00Z' END""");
        assertThat(ids("?from=2026-12-10&to=2026-12-10")).containsExactly(3, 2);
        assertThat(ids("?from=2026-12-11")).containsExactly(4);
        assertThat(ids("?to=2026-12-09")).containsExactly(1);
    }

    @Test
    void pagingClamped() throws Exception {
        write(null, "A", AuditTarget.booking(1), null, null);
        write(null, "A", AuditTarget.booking(2), null, null);
        call(manager, "GET", LOG + "?page=-1&size=9999", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(200))
                .andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.items", hasSize(2)));
        assertThat(ids("?page=1&size=1")).containsExactly(1);
    }

    @Test
    void actorNamesAndStates() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long studentUser = jdbc.sql("SELECT id FROM users WHERE student_id = ?").param(s).query(Long.class).single();
        call(manager, "PUT", "/admin/settings", "{\"HOLD_HOURS\":12}").andExpect(status().isOk());
        write(studentUser, "B", AuditTarget.booking(1), Map.of("a", Map.of("b", 2)), "vì sao");
        write(null, "C", AuditTarget.booking(1), null, null);
        call(manager, "GET", LOG, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[2].actor", notNullValue()))
                .andExpect(jsonPath("$.items[2].actorRoles").value("DORM_MANAGER"))
                .andExpect(jsonPath("$.items[2].before.value").value("24"))
                .andExpect(jsonPath("$.items[2].after.value").value("12"))
                .andExpect(jsonPath("$.items[1].actor").value("SE180001"))
                .andExpect(jsonPath("$.items[1].before", nullValue()))
                .andExpect(jsonPath("$.items[1].after.a.b").value(2))
                .andExpect(jsonPath("$.items[1].reason").value("vì sao"))
                .andExpect(jsonPath("$.items[1].occurredAt", notNullValue()))
                .andExpect(jsonPath("$.items[0].actor", nullValue()));
        assertThat(ids("?actor=se1800")).containsExactly(2);
        assertThat(ids("?actor=%25")).isEmpty();
    }

    @Test
    void checkNow() throws Exception {
        write(null, "A", AuditTarget.booking(1), null, null);
        call(manager, "GET", LOG + "/check", null).andExpect(status().isNoContent());
        int id = read(call(manager, "POST", LOG + "/check", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.passed").value(true)).andExpect(jsonPath("$.rowCount").value(1))
                .andExpect(jsonPath("$.checkedBy", notNullValue())), "$.id");
        call(manager, "GET", LOG + "/check", null).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        tamper("UPDATE audit_log SET reason = 'sửa lén'");
        call(manager, "POST", LOG + "/check", null).andExpect(status().isOk()).andExpect(jsonPath("$.passed").value(false))
                .andExpect(jsonPath("$.errorKind").value("CONTENT")).andExpect(jsonPath("$.brokenId").value(1));
    }

    @Test
    void todoOnlyWhenBrokenAndAllowed() throws Exception {
        write(null, "A", AuditTarget.booking(1), null, null);
        call(manager, "GET", "/dashboard/todo", null).andExpect(jsonPath("$[*].key", not(hasItem("AUDIT_BROKEN"))));
        tamper("UPDATE audit_log SET reason = 'sửa lén'");
        call(manager, "POST", LOG + "/check", null).andExpect(status().isOk());
        call(manager, "GET", "/dashboard/todo", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].key").value("AUDIT_BROKEN"))
                .andExpect(jsonPath("$[0].label").value("Nhật ký kiểm toán bị sửa"))
                .andExpect(jsonPath("$[0].count").value(1)).andExpect(jsonPath("$[0].link").value("/audit-log"));
        for (String t : new String[] {staff, accountant}) {
            call(t, "GET", "/dashboard/todo", null).andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].key", not(hasItem("AUDIT_BROKEN"))));
        }
        tamper("UPDATE audit_log SET reason = NULL");
        call(manager, "POST", LOG + "/check", null).andExpect(jsonPath("$.passed").value(true));
        call(manager, "GET", "/dashboard/todo", null).andExpect(jsonPath("$[*].key", not(hasItem("AUDIT_BROKEN"))));
    }

    @Test
    void viewingIsNotAudited() throws Exception {
        call(manager, "GET", LOG, null).andExpect(status().isOk());
        call(manager, "POST", LOG + "/check", null).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM audit_log")).isZero();
    }
}
