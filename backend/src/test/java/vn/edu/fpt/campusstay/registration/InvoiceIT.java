package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import java.sql.Timestamp;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 9 tests 1, 12 (first case) and 13: invoices made with the application, in the same transaction. */
class InvoiceIT extends PaymentTestBase {

    long r4;

    @BeforeEach
    void setUp() {
        resetDeposit();
        r4 = roomType("R4", 4);
        room(buildingA, r4, "101", Gender.MALE);
        price(spring, r4, 2_500_000);
    }

    // R5: TC-182
    @Test
    void newStudentWithoutDeposit_getsRoomAndDepositLines_atTodaysPrices() throws Exception {
        long anId = student("SE180001", Gender.MALE);
        String an = token(anId);
        long app = id(applyNew(an, r4).andExpect(status().isCreated()));

        Map<String, Object> inv = invoiceOf(app);
        assertThat((String) inv.get("code")).matches("CS\\d{8}");
        assertThat(inv).containsEntry("kind", "REGISTRATION").containsEntry("status", "UNPAID")
                .containsEntry("student_id", anId).containsEntry("term_id", spring);
        assertThat(money(inv.get("amount"))).isEqualByComparingTo("2500000");
        assertThat(money(inv.get("paid_amount"))).isEqualByComparingTo("0");
        Timestamp hold = jdbc.sql("SELECT hold_expires_at FROM room_applications WHERE id = ?").param(app)
                .query(Timestamp.class).single();
        assertThat(inv.get("due_at")).isEqualTo(hold);
        assertThat(lines(invoiceId(app))).extracting(l -> l.get("line_type")).containsExactly("ROOM_FEE");
        assertThat(lines(invoiceId(app))).extracting(l -> money(l.get("amount")).longValue()).containsExactly(2_500_000L);

        // The price changes afterwards: the invoice keeps what it was made with.
        jdbc.sql("UPDATE term_room_prices SET price = 9000000 WHERE term_id = ?").param(spring).update();
        assertThat(money(invoiceOf(app).get("amount"))).isEqualByComparingTo("2500000");

        call(an, "GET", "/me/invoices", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value((String) inv.get("code")))
                .andExpect(jsonPath("$[0].amount").value(2_500_000))
                .andExpect(jsonPath("$[0].remaining").value(2_500_000))
                .andExpect(jsonPath("$[0].applicationId").value(app))
                .andExpect(jsonPath("$[0].lines.length()").value(1))
                // SePay only hears VietinBank personal-account transfers whose content starts with SEVQR.
                .andExpect(jsonPath("$[0].payment.content").value("SEVQR " + inv.get("code")))
                .andExpect(jsonPath("$[0].payment.qrUrl").value(
                        "https://img.vietqr.io/image/970422-0000000000-compact2.png?amount=2500000&addInfo=SEVQR%20"
                                + inv.get("code") + "&accountName=KTX%20DAI%20HOC%20FPT"));
    }

    @Test
    void qrUrl_followsTheBankSettings() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        applyNew(an, r4).andExpect(status().isCreated());
        call(bearer(vn.edu.fpt.campusstay.auth.Role.DORM_MANAGER), "PUT", "/admin/settings", """
                {"BANK_BIN":"970436","BANK_ACCOUNT_NO":"1234567890123","BANK_ACCOUNT_NAME":"KTX FPT"}""")
                .andExpect(status().isOk());
        call(an, "GET", "/me/invoices", null)
                .andExpect(jsonPath("$[0].payment.qrUrl").value(org.hamcrest.Matchers.startsWith(
                        "https://img.vietqr.io/image/970436-1234567890123-compact2.png?amount=2500000&addInfo=SEVQR%20CS")))
                .andExpect(jsonPath("$[0].payment.accountNo").value("1234567890123"))
                .andExpect(jsonPath("$[0].payment.accountName").value("KTX FPT"));
    }

    @Test
    void renewerWithHeldDeposit_getsRoomLineOnly() throws Exception {
        long anId = student("SE180001", Gender.MALE);
        long room = jdbc.sql("SELECT id FROM rooms WHERE room_number = '101'").query(Long.class).single();
        booking(anId, bed(room, "B2"), fall, "CHECKED_IN");
        heldDeposit(anId);
        inRenewalWindow();
        long app = id(call(token(anId), "POST", "/me/applications", """
                {"type":"RENEWAL"}""").andExpect(status().isCreated()));

        assertThat(lines(invoiceId(app))).extracting(l -> l.get("line_type")).containsExactly("ROOM_FEE");
        assertThat(money(invoiceOf(app).get("amount"))).isEqualByComparingTo("2500000");
    }

    // R5: TC-185
    @Test
    void cancellingAnUnpaidApplication_cancelsItsInvoice() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long app = id(applyNew(an, r4));
        call(an, "POST", "/me/applications/" + app + "/cancel", null).andExpect(status().isOk());
        assertThat(invoiceOf(app)).containsEntry("status", "CANCELLED");

        String binh = token(student("SE180002", Gender.MALE));
        long other = id(applyNew(binh, r4));
        call(manager, "POST", "/admin/applications/" + other + "/cancel", """
                {"reason":"Sai thông tin"}""").andExpect(status().isOk());
        assertThat(invoiceOf(other)).containsEntry("status", "CANCELLED");
    }


    /**
     * Lát 23 (V20): an invoice paid before lát 23 keeps its 500.000 deposit line, and V20 already sent that deposit back
     * as a DEPOSIT refund. Cancelling the application afterwards gives back only the rest, never the deposit twice.
     */
    @Test
    void cancellingAnOldPaidInvoice_depositPartNotRefundedTwice() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long app = id(applyNew(an, r4));
        long inv = invoiceId(app);
        jdbc.sql("INSERT INTO invoice_lines (invoice_id, line_type, description, amount) VALUES (?, 'DEPOSIT', 'Tiền cọc', 500000)")
                .param(inv).update();
        jdbc.sql("UPDATE invoices SET amount = amount + 500000 WHERE id = ?").param(inv).update();
        long tx = pay(code(app), 3_000_000);
        assertThat(appStatus(app)).isEqualTo("PAID_WAITING_ALLOCATION");

        call(manager, "POST", "/admin/applications/" + app + "/cancel", """
                {"reason":"Sinh viên xin hủy"}""").andExpect(status().isOk());
        assertThat(invoiceOf(app)).containsEntry("status", "CANCELLED");
        assertThat(money(tx(tx).get("refund_due"))).isEqualByComparingTo("2500000");
    }
    @Test
    void expiredHoldCleanedUpOnReapply_cancelsItsInvoice() throws Exception {
        String an = token(student("SE180001", Gender.MALE));
        long app = id(applyNew(an, r4));
        clock.set(NOW.plus(DAY.multipliedBy(2)));
        applyNew(an, r4).andExpect(status().isCreated());
        assertThat(invoiceOf(app)).containsEntry("status", "CANCELLED");
    }
}
