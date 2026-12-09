package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 9 §9 test 11: 2.000 students, 5.000 invoices → every dashboard endpoint answers in under a second. */
class DashboardPerfIT extends OperationsTestBase {

    @Test
    void everyEndpointUnderOneSecond() throws Exception {
        jdbc.sql("""
                INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                SELECT ?, ?, 1, 'P' || n, CASE WHEN n % 2 = 0 THEN 'MALE' ELSE 'FEMALE' END FROM generate_series(1, 150) n""")
                .params(buildingA, r4).update();
        jdbc.sql("INSERT INTO bed_spaces (room_id, label) SELECT r.id, 'B' || n FROM rooms r CROSS JOIN generate_series(1, 4) n").update();
        jdbc.sql("""
                INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status)
                SELECT 'SE' || lpad(n::text, 6, '0'), 'p' || n || '@fpt.edu.vn', 'Sinh viên ' || n,
                       CASE WHEN n % 2 = 0 THEN 'MALE' ELSE 'FEMALE' END, 'K18', 'SE', 'ACTIVE'
                FROM generate_series(1, 2000) n""").update();
        // 600 beds taken in Fall (checked in), the rest of the students only have invoices.
        jdbc.sql("""
                INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date)
                SELECT s.id, b.id, ?, 'CHECKED_IN', DATE '2026-09-07'
                FROM (SELECT id, row_number() OVER (ORDER BY id) AS k FROM students) s
                JOIN (SELECT id, row_number() OVER (ORDER BY id) AS k FROM bed_spaces) b ON b.k = s.k""").param(fall).update();
        jdbc.sql("""
                INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                SELECT s.id, ?, (ARRAY['REGISTRATION', 'UTILITY', 'DAMAGE', 'ROOM_DIFF'])[n % 4 + 1], 1000000,
                       CASE n % 3 WHEN 0 THEN 1000000 WHEN 1 THEN 300000 ELSE 0 END,
                       CASE n % 3 WHEN 0 THEN 'PAID' WHEN 1 THEN 'PARTIALLY_PAID' ELSE 'UNPAID' END,
                       CAST(? AS timestamptz) - (n % 40) * INTERVAL '1 day', ?
                FROM generate_series(1, 5000) n JOIN (SELECT id, row_number() OVER (ORDER BY id) AS k FROM students) s
                  ON s.k = n % 2000 + 1""").params(fall, ts(NOW.plusSeconds(20 * 86_400)), ts(NOW)).update();
        jdbc.sql("""
                INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, invoice_id, result, created_at)
                SELECT 'DEMO', 'P' || i.id, i.paid_amount, i.code, CAST(? AS timestamptz) - (i.id % 180) * INTERVAL '1 day', i.id, 'MATCHED', ?
                FROM invoices i WHERE i.paid_amount > 0""").params(ts(NOW), ts(NOW)).update();

        String[] paths = {"/dashboard/occupancy", "/dashboard/applications", "/dashboard/todo", "/dashboard/revenue",
                "/dashboard/debts", "/dashboard/debts?overdue=true&staying=false", "/dashboard/debts.csv"};
        for (String p : paths) {
            call(accountant, "GET", p, null).andExpect(status().isOk()); // warm-up
            long start = System.nanoTime();
            call(accountant, "GET", p, null).andExpect(status().isOk());
            long ms = (System.nanoTime() - start) / 1_000_000;
            assertThat(ms).as(p + " took " + ms + " ms").isLessThan(1000);
        }
    }
}
