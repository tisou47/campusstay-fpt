package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.auth.Role;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 9 §9 test 8 (§3.7). */
class DashboardPermissionIT extends OperationsTestBase {

    static final String[] STAFF_PARTS = {"/dashboard/occupancy", "/dashboard/applications", "/dashboard/todo"};
    static final String[] MONEY_PARTS = {"/dashboard/revenue", "/dashboard/debts", "/dashboard/debts.csv"};

    @Test
    void studentNothing_staffNoMoney_managerAndAccountantAll() throws Exception {
        String student = bearer(Role.STUDENT);
        for (String p : STAFF_PARTS) {
            call(student, "GET", p, null).andExpect(status().isForbidden());
            for (String t : new String[] {staff, manager, accountant}) {
                call(t, "GET", p, null).andExpect(status().isOk());
            }
        }
        for (String p : MONEY_PARTS) {
            call(student, "GET", p, null).andExpect(status().isForbidden());
            call(staff, "GET", p, null).andExpect(status().isForbidden());
            call(manager, "GET", p, null).andExpect(status().isOk());
            call(accountant, "GET", p, null).andExpect(status().isOk());
        }
        call(null, "GET", "/dashboard/todo", null).andExpect(status().isUnauthorized());
    }
}
