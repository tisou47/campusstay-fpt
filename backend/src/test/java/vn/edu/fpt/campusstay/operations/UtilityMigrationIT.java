package vn.edu.fpt.campusstay.operations;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import vn.edu.fpt.campusstay.IntegrationTest;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lát 24 spec §7: what V21 does to prices, quotas and monthly periods left from before. Migrates a schema of its own to
 * V20, fills it, then runs V21 (the shared schema is already past it).
 */
class UtilityMigrationIT extends IntegrationTest {

    static final String SCHEMA = "utility_check";

    @Autowired DataSource dataSource;
    @Autowired JdbcClient shared;

    Connection conn;
    JdbcClient db;
    long type;
    long room;
    long student;
    long booking;
    long term;

    @BeforeEach
    void toV20() throws Exception {
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
        flyway("20").migrate();
        conn = dataSource.getConnection();
        conn.createStatement().execute("SET search_path TO " + SCHEMA);
        db = JdbcClient.create(new SingleConnectionDataSource(conn, true));
        term = db.sql("""
                        INSERT INTO academic_terms (season, year, code, name, start_date, end_date, status)
                        VALUES ('FALL', 2026, 'FALL_2026', 'Fall2026', '2026-09-07', '2026-12-31', 'ACTIVE') RETURNING id""")
                .query(Long.class).single();
        long building = db.sql("INSERT INTO buildings (code, name) VALUES ('DOM_A', 'Tòa A') RETURNING id").query(Long.class).single();
        type = db.sql("""
                        INSERT INTO room_types (code, name, capacity, elec_quota_kwh_per_bed_month, water_quota_m3_per_bed_month)
                        VALUES ('R4', 'Phòng 4 người', 4, 50, 4) RETURNING id""").query(Long.class).single();
        room = db.sql("""
                        INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                        VALUES (?, ?, 1, '101', 'MALE') RETURNING id""").params(building, type).query(Long.class).single();
        long bed = db.sql("INSERT INTO bed_spaces (room_id, label) VALUES (?, 'B1') RETURNING id").param(room).query(Long.class).single();
        student = db.sql("""
                        INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status)
                        VALUES ('SE180001', 'se180001@fpt.edu.vn', 'Sinh viên A', 'MALE', 'K18', 'SE', 'ACTIVE') RETURNING id""")
                .query(Long.class).single();
        booking = db.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date)
                        VALUES (?, ?, ?, 'CHECKED_IN', '2026-09-07') RETURNING id""").params(student, bed, term)
                .query(Long.class).single();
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

    void toV21() {
        flyway("21").migrate();
    }

    void setting(String key, String value) {
        db.sql("INSERT INTO system_settings (key, value, value_type) VALUES (?, ?, 'MONEY')").params(key, value).update();
    }

    String setting(String key) {
        return db.sql("SELECT value FROM system_settings WHERE key = ?").param(key).query(String.class).single();
    }

    long period(String month, String status) {
        long id = db.sql("INSERT INTO utility_periods (month, status, preview_hash, created_at) VALUES (CAST(? AS date), ?, 'h', now()) RETURNING id")
                .params(month, status).query(Long.class).single();
        db.sql("""
                        INSERT INTO meter_readings (period_id, room_id, elec_prev, elec_curr, water_prev, water_curr, entered_at)
                        VALUES (?, ?, 1000, 1260, 100, 116, now())""").params(id, room).update();
        db.sql("""
                        INSERT INTO utility_room_results (period_id, room_id, days, total_nights, elec_used, water_used, elec_quota,
                            water_quota, elec_excess, water_excess, elec_price, water_price, elec_amount, water_amount, total)
                        VALUES (?, ?, 30, 30, 260, 16, 50, 4, 210, 12, 3500, 15000, 735000, 180000, 915000)""")
                .params(id, room).update();
        db.sql("INSERT INTO utility_shares (period_id, room_id, booking_id, student_id, nights, amount) VALUES (?, ?, ?, ?, 30, 915000)")
                .params(id, room, booking, student).update();
        return id;
    }

    @Test
    void defaultPrices_changed() {
        setting("ELEC_PRICE_PER_KWH", "3500");
        setting("WATER_PRICE_PER_M3", "15000");
        toV21();
        assertThat(setting("ELEC_PRICE_PER_KWH")).isEqualTo("2500");
        assertThat(setting("WATER_PRICE_PER_M3")).isEqualTo("10000");
    }

    @Test
    void editedPrices_kept() {
        setting("ELEC_PRICE_PER_KWH", "4000");
        setting("WATER_PRICE_PER_M3", "12000");
        toV21();
        assertThat(setting("ELEC_PRICE_PER_KWH")).isEqualTo("4000");
        assertThat(setting("WATER_PRICE_PER_M3")).isEqualTo("12000");
    }

    @Test
    void previewedMonth_backToOpen_readingsKept() {
        long p = period("2026-11-01", "PREVIEWED");
        toV21();
        Map<String, Object> row = db.sql("SELECT status, preview_hash, previewed_at FROM utility_periods WHERE id = ?").param(p)
                .query().singleRow();
        assertThat(row).containsEntry("status", "OPEN").containsEntry("preview_hash", null).containsEntry("previewed_at", null);
        assertThat(db.sql("SELECT count(*) FROM utility_room_results WHERE period_id = ?").param(p).query(Long.class).single()).isZero();
        assertThat(db.sql("SELECT count(*) FROM utility_shares WHERE period_id = ?").param(p).query(Long.class).single()).isZero();
        assertThat(db.sql("SELECT elec_curr FROM meter_readings WHERE period_id = ?").param(p).query(BigDecimal.class).single())
                .isEqualByComparingTo("1260");
    }

    @Test
    void legacyIssuedMonth_detailUnchanged() {
        long p = period("2026-10-01", "ISSUED");
        long invoice = db.sql("""
                        INSERT INTO invoices (student_id, term_id, utility_period_id, kind, amount, status, due_at, created_at)
                        VALUES (?, ?, ?, 'UTILITY', 915000, 'UNPAID', now(), now()) RETURNING id""")
                .params(student, term, p).query(Long.class).single();
        db.sql("UPDATE utility_shares SET invoice_id = ? WHERE period_id = ?").params(invoice, p).update();
        toV21();
        assertThat(db.sql("SELECT status FROM utility_periods WHERE id = ?").param(p).query(String.class).single()).isEqualTo("ISSUED");
        Map<String, Object> rr = db.sql("SELECT elec_quota, total, run_id FROM utility_room_results WHERE period_id = ?").param(p)
                .query().singleRow();
        assertThat((BigDecimal) rr.get("total")).isEqualByComparingTo("915000");
        assertThat((BigDecimal) rr.get("elec_quota")).isEqualByComparingTo("50");
        assertThat(rr.get("run_id")).isNull();
        assertThat(db.sql("SELECT invoice_id FROM utility_shares WHERE period_id = ?").param(p).query(Long.class).single())
                .isEqualTo(invoice);
    }

    @Test
    void roomTypes_getTermQuotaDefaults() {
        toV21();
        Map<String, Object> rt = db.sql("""
                        SELECT elec_quota_kwh_per_room_term, water_quota_m3_per_room_term, elec_quota_kwh_per_bed_month
                        FROM room_types WHERE id = ?""").param(type).query().singleRow();
        assertThat((BigDecimal) rt.get("elec_quota_kwh_per_room_term")).isEqualByComparingTo("200");
        assertThat((BigDecimal) rt.get("water_quota_m3_per_room_term")).isEqualByComparingTo("12");
        assertThat((BigDecimal) rt.get("elec_quota_kwh_per_bed_month")).isEqualByComparingTo("50");
    }
}
