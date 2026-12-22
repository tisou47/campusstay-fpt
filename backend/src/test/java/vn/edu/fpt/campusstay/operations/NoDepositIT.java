package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lát 23, BR-TT-03: no deposit in any money flow. The student still has a HELD deposit row (as before V20): the code
 * must not read it. Bồi thường and ở quá hạn are invoiced in full; open invoices stay open for the debt reminder.
 */
class NoDepositIT extends OperationsTestBase {

    @Autowired StayService stays;

    long student;
    long booking;

    @BeforeEach
    void checkedIn() {
        student = student("SE180001", Gender.MALE);
        booking = booking(student, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        checkInRecord(booking);
        heldDeposit(student);
    }

    String body(Map<String, String> conditions) {
        return "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(items(conditions));
    }

    @Test
    void checkout_damage_isFullInvoice() throws Exception {
        checkOutAndSettle(booking, body(Map.of("CEILING_LIGHT", "DAMAGED"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.damageAmount").value(300_000))
                .andExpect(jsonPath("$.damageInvoiceAmount").value(300_000));
        Map<String, Object> inv = jdbc.sql("SELECT i.amount, l.description FROM invoices i JOIN invoice_lines l ON l.invoice_id = i.id"
                + " WHERE i.kind = 'DAMAGE' AND i.student_id = ?").param(student).query().singleRow();
        assertThat(money(inv.get("amount"))).isEqualByComparingTo("300000");
        assertThat((String) inv.get("description")).doesNotContain("cọc");
    }

    @Test
    void checkout_openUtilityInvoice_staysOpen() throws Exception {
        long utility = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, 'UTILITY', 200000, 0, 'UNPAID', now(), now()) RETURNING id""")
                .params(student, fall).query(Long.class).single();
        checkOutAndSettle(booking, body(Map.of())).andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(0));
        Map<String, Object> inv = jdbc.sql("SELECT status, paid_amount FROM invoices WHERE id = ?").param(utility).query().singleRow();
        assertThat(inv.get("status")).isEqualTo("UNPAID");
        assertThat(money(inv.get("paid_amount"))).isEqualByComparingTo("0");
        assertThat(count("SELECT count(*) FROM payment_transactions")).isZero();
    }

    @Test
    void checkout_noDepositRefund() throws Exception {
        checkOutAndSettle(booking, body(Map.of())).andExpect(status().isOk())
                .andExpect(jsonPath("$.depositAmount").value(0)).andExpect(jsonPath("$.refundAmount").value(0));
        assertThat(count("SELECT count(*) FROM refunds WHERE kind = 'DEPOSIT'")).isZero();
        assertThat(count("SELECT count(*) FROM deposits WHERE status = 'HELD'")).isEqualTo(1); // V20 retires it, not check-out
        assertThat(jdbc.sql("SELECT deposit_id FROM checkout_settlements").query().singleRow().get("deposit_id")).isNull();
    }

    @Test
    void noShow_onlyRoomFeeRefund() {
        long assigned = booking(student("SE180002", Gender.MALE), bed(room(r4, "102", Gender.MALE), "B1"), spring, "ASSIGNED");
        heldDeposit(jdbc.sql("SELECT student_id FROM bookings WHERE id = ?").param(assigned).query(Long.class).single());
        stays.noShow(assigned, java.time.LocalDate.parse("2027-04-01"));
        assertThat(bookingStatus(assigned)).isEqualTo("NO_SHOW");
        assertThat(count("SELECT count(*) FROM refunds WHERE kind = 'DEPOSIT'")).isZero();
    }

    @Test
    void settingsList_hasNoDepositAmount() throws Exception {
        call(accountant, "GET", "/admin/settings", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key == 'DEPOSIT_AMOUNT')]").isEmpty());
    }

    @Test
    void revenue_hasNoDepositsField() throws Exception {
        call(accountant, "GET", "/dashboard/revenue?termId=" + fall, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.deposits").doesNotExist());
    }
}
