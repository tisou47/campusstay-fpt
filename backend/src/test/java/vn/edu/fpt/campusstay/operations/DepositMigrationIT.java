package vn.edu.fpt.campusstay.operations;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.edu.fpt.campusstay.IntegrationTest;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lát 23 spec 2 "Cọc đã thu": what V20 does to deposits and registration invoices left from before. Migrates a schema
 * of its own to V19, fills it, then runs V20 (the shared schema is already past it).
 */
class DepositMigrationIT extends IntegrationTest {

    static final String SCHEMA = "deposit_check";

    @Autowired DataSource dataSource;
    @Autowired JdbcClient shared;

    Connection conn;
    JdbcClient db;
    long term1;
    long term2;
    long bed;

    @BeforeEach
    void toV19() throws Exception {
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
        flyway("19").migrate();
        conn = dataSource.getConnection();
        conn.createStatement().execute("SET search_path TO " + SCHEMA);
        db = JdbcClient.create(new SingleConnectionDataSource(conn, true));
        term1 = db.sql("""
                        INSERT INTO academic_terms (season, year, code, name, start_date, end_date, status)
                        VALUES ('FALL', 2026, 'FALL_2026', 'Fall 2026', '2026-09-07', '2026-12-31', 'ACTIVE') RETURNING id""")
                .query(Long.class).single();
        term2 = db.sql("""
                        INSERT INTO academic_terms (season, year, code, name, start_date, end_date, status)
                        VALUES ('SPRING', 2027, 'SPRING_2027', 'Spring 2027', '2027-01-04', '2027-04-30', 'OPEN') RETURNING id""")
                .query(Long.class).single();
        long building = db.sql("INSERT INTO buildings (code, name) VALUES ('DOM_A', 'Tòa A') RETURNING id").query(Long.class).single();
        long type = db.sql("INSERT INTO room_types (code, name, capacity) VALUES ('R2', 'Phòng 2 người', 2) RETURNING id")
                .query(Long.class).single();
        long room = db.sql("""
                        INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                        VALUES (?, ?, 1, '101', 'MALE') RETURNING id""").params(building, type).query(Long.class).single();
        bed = db.sql("INSERT INTO bed_spaces (room_id, label) VALUES (?, 'B1') RETURNING id").param(room).query(Long.class).single();
    }

    @AfterEach
    void drop() throws Exception {
        conn.createStatement().execute("RESET search_path"); // the pool hands this connection to later tests
        conn.close();
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
    }

    Flyway flyway(String target) {
        return Flyway.configure().dataSource(dataSource).schemas(SCHEMA).locations("classpath:db/migration").target(target).load();
    }

    void toV20() {
        flyway("20").migrate();
    }

    long student(String code) {
        return db.sql("""
                        INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status)
                        VALUES (?, ?, ?, 'MALE', 'K18', 'SE', 'ACTIVE') RETURNING id""")
                .params(code, code.toLowerCase() + "@fpt.edu.vn", "Sinh viên " + code).query(Long.class).single();
    }

    long booking(long student, long term, String status) {
        return db.sql("INSERT INTO bookings (student_id, bed_space_id, term_id, status) VALUES (?, ?, ?, ?) RETURNING id")
                .params(student, bed, term, status).query(Long.class).single();
    }

    long deposit(long student, String status) {
        return db.sql("""
                        INSERT INTO deposits (student_id, amount, status, created_at) VALUES (?, 500000, ?, now()) RETURNING id""")
                .params(student, status).query(Long.class).single();
    }

    /** A registration invoice of 4.200.000 room fee + 500.000 deposit, {@code paid} of it paid. */
    long registration(long student, long paid) {
        long id = db.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, 'REGISTRATION', 4700000, ?, ?, now() + interval '1 day', now()) RETURNING id""")
                .params(student, term2, paid, paid == 0 ? "UNPAID" : "PARTIALLY_PAID").query(Long.class).single();
        db.sql("INSERT INTO invoice_lines (invoice_id, line_type, description, amount) VALUES (?, 'ROOM_FEE', 'Tiền phòng', 4200000)")
                .param(id).update();
        db.sql("INSERT INTO invoice_lines (invoice_id, line_type, description, amount) VALUES (?, 'DEPOSIT', 'Tiền cọc', 500000)")
                .param(id).update();
        return id;
    }

    long payment(long invoice, long amount, String at) {
        return db.sql("""
                        INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, invoice_id, result, created_at)
                        VALUES ('SEPAY', ?, ?, 'x', CAST(? AS timestamptz), ?, 'UNDERPAID', now()) RETURNING id""")
                .params("T" + invoice + at, amount, at, invoice).query(Long.class).single();
    }

    List<Map<String, Object>> refunds(long student) {
        return db.sql("SELECT kind, amount, reason, booking_id FROM refunds WHERE student_id = ?").param(student).query().listOfRows();
    }

    /** Review: dated by the business clock, so on the demo machine (clock moved forward) the refund is not in the past. */
    @Test
    void datedByBusinessClock() {
        long an = student("SE180001");
        booking(an, term1, "CHECKED_IN");
        deposit(an, "HELD");
        db.sql("UPDATE demo_clock SET offset_seconds = 864000 WHERE id = 1").update(); // 10 days
        toV20();
        assertThat(db.sql("SELECT created_at > now() + interval '9 days' FROM refunds").query(Boolean.class).single()).isTrue();
    }

    @Test
    void heldDeposit_becomesFullRefund() {
        long an = student("SE180001");
        long b = booking(an, term1, "CHECKED_IN");
        long dep = deposit(an, "HELD");
        long damage = db.sql("""
                        INSERT INTO invoices (student_id, term_id, booking_id, kind, amount, status, created_at)
                        VALUES (?, ?, ?, 'DAMAGE', 300000, 'UNPAID', now()) RETURNING id""")
                .params(an, term1, b).query(Long.class).single();
        toV20();
        assertThat(refunds(an)).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("kind", "DEPOSIT").containsEntry("reason", "Hoàn cọc: KTX bỏ thu cọc")
                    .containsEntry("booking_id", b);
            assertThat((BigDecimal) r.get("amount")).isEqualByComparingTo("500000");
        });
        assertThat(db.sql("SELECT status FROM deposits WHERE id = ?").param(dep).query(String.class).single()).isEqualTo("SETTLED");
        assertThat(db.sql("SELECT status FROM invoices WHERE id = ?").param(damage).query(String.class).single()).isEqualTo("UNPAID");
    }

    @Test
    void depositOnNewestBooking() {
        long an = student("SE180001");
        booking(an, term1, "CHECKED_IN");
        long newer = booking(an, term2, "ASSIGNED");
        deposit(an, "HELD");
        toV20();
        assertThat(refunds(an)).singleElement().satisfies(r -> assertThat(r).containsEntry("booking_id", newer));
    }

    @Test
    void depositWithoutBooking_nullBooking() {
        long an = student("SE180001");
        deposit(an, "HELD");
        toV20();
        assertThat(refunds(an)).singleElement().satisfies(r -> assertThat(r.get("booking_id")).isNull());
    }

    @Test
    void unpaidInvoice_depositLineRemoved() {
        long an = student("SE180001");
        long inv = registration(an, 0);
        toV20();
        assertThat((BigDecimal) db.sql("SELECT amount FROM invoices WHERE id = ?").param(inv).query(BigDecimal.class).single())
                .isEqualByComparingTo("4200000");
        assertThat(db.sql("SELECT line_type FROM invoice_lines WHERE invoice_id = ?").param(inv).query(String.class).list())
                .containsExactly("ROOM_FEE");
        assertThat(db.sql("SELECT status FROM invoices WHERE id = ?").param(inv).query(String.class).single()).isEqualTo("UNPAID");
    }

    @Test
    void partialInvoice_overpaid_becomesPaidWithRefundDue() {
        long an = student("SE180001");
        long inv = registration(an, 4_500_000);
        long first = payment(inv, 4_000_000, "2026-12-01T03:00:00Z");
        long latest = payment(inv, 500_000, "2026-12-02T03:00:00Z");
        toV20();
        Map<String, Object> row = db.sql("SELECT amount, status, paid_at FROM invoices WHERE id = ?").param(inv).query().singleRow();
        assertThat((BigDecimal) row.get("amount")).isEqualByComparingTo("4200000");
        assertThat(row).containsEntry("status", "PAID");
        assertThat(row.get("paid_at")).isNotNull();
        assertThat(db.sql("SELECT refund_due FROM payment_transactions WHERE id = ?").param(latest).query(BigDecimal.class).single())
                .isEqualByComparingTo("300000");
        assertThat(db.sql("SELECT refund_due FROM payment_transactions WHERE id = ?").param(first).query(BigDecimal.class).single())
                .isEqualByComparingTo("0");
    }

    @Test
    void settledDeposit_untouched() {
        long an = student("SE180001");
        deposit(an, "SETTLED");
        toV20();
        assertThat(refunds(an)).isEmpty();
    }

    @Test
    void eachChange_audited() {
        long an = student("SE180001");
        deposit(an, "HELD");
        long binh = student("SE180002");
        long inv = registration(binh, 0);
        toV20();
        List<Map<String, Object>> rows = db.sql("SELECT actor_id, action, target_type, target_id FROM audit_log ORDER BY id")
                .query().listOfRows();
        assertThat(rows).hasSize(2).allSatisfy(r -> assertThat(r.get("actor_id")).isNull());
        assertThat(rows).extracting(r -> r.get("target_type") + ":" + r.get("target_id"))
                .containsExactlyInAnyOrder("STUDENT:" + an, "INVOICE:" + inv);
        // The chain still holds: each row's hash is computed from the one before.
        assertThat(db.sql("""
                        SELECT count(*) FROM audit_log a
                        WHERE a.hash <> audit_log_hash(a.id, a.occurred_at, a.actor_id, a.actor_roles, a.action, a.target_type,
                                                       a.target_id, a.before_state, a.after_state, a.reason, a.prev_hash)
                           OR a.prev_hash <> coalesce((SELECT p.hash FROM audit_log p WHERE p.id < a.id ORDER BY p.id DESC LIMIT 1),
                                                      repeat('0', 64))""").query(Long.class).single()).isZero();
    }
}
