package vn.edu.fpt.campusstay.registration;

import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.payment.PaymentService;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Slice 4 helpers on top of the registration fixtures. Deposit is reset to its default of 500000. */
abstract class PaymentTestBase extends RegistrationTestBase {

    static final long DEPOSIT = 500_000;

    @Autowired RegistrationService registration;
    @Autowired PaymentService payments;

    /** Deposit and bank settings back to their defaults. */
    void resetDeposit() {
        for (SettingKey key : SettingKey.values()) {
            if (key.group().equals("FINANCE")) {
                jdbc.sql("UPDATE system_settings SET value = ? WHERE key = ?").params(key.defaultValue(), key.name()).update();
            }
        }
    }

    /** The invoice row of an application, as a column map. */
    Map<String, Object> invoiceOf(long applicationId) {
        return jdbc.sql("SELECT * FROM invoices WHERE application_id = ?").param(applicationId).query().singleRow();
    }

    long invoiceId(long applicationId) {
        return ((Number) invoiceOf(applicationId).get("id")).longValue();
    }

    String code(long applicationId) {
        return (String) invoiceOf(applicationId).get("code");
    }

    List<Map<String, Object>> lines(long invoiceId) {
        return jdbc.sql("SELECT line_type, amount FROM invoice_lines WHERE invoice_id = ? ORDER BY id")
                .param(invoiceId).query().listOfRows();
    }

    long heldDeposits(long studentId) {
        return jdbc.sql("SELECT count(*) FROM deposits WHERE student_id = ? AND status = 'HELD'").param(studentId)
                .query(Long.class).single();
    }

    void heldDeposit(long studentId) {
        jdbc.sql("INSERT INTO deposits (student_id, amount, status, created_at) VALUES (?, ?, 'HELD', now())")
                .params(studentId, DEPOSIT).update();
    }

    String appStatus(long applicationId) {
        return jdbc.sql("SELECT status FROM room_applications WHERE id = ?").param(applicationId).query(String.class).single();
    }

    /** A transfer through the same service the webhook uses; returns the transaction id. */
    long pay(String content, long amount) {
        return payments.receive("TEST", UUID.randomUUID().toString(), BigDecimal.valueOf(amount), content, clock.instant(), null)
                .orElseThrow();
    }

    Map<String, Object> tx(long id) {
        return jdbc.sql("SELECT * FROM payment_transactions WHERE id = ?").param(id).query().singleRow();
    }

    static BigDecimal money(Object o) {
        return (BigDecimal) o;
    }
}
