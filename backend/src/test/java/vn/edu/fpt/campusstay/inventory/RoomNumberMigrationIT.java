package vn.edu.fpt.campusstay.inventory;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import vn.edu.fpt.campusstay.IntegrationTest;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Lát 26 dòng 2: V23 stops on room numbers that differ only in case, naming them, and creates nothing. */
class RoomNumberMigrationIT extends IntegrationTest {

    static final String SCHEMA = "room_number_check";

    @Autowired DataSource dataSource;
    @Autowired JdbcClient shared;

    Connection conn;
    JdbcClient db;
    long building;
    long type;

    @BeforeEach
    void toV22() throws Exception {
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
        flyway("22").migrate();
        conn = dataSource.getConnection();
        conn.createStatement().execute("SET search_path TO " + SCHEMA);
        db = JdbcClient.create(new SingleConnectionDataSource(conn, true));
        building = db.sql("INSERT INTO buildings (code, name) VALUES ('DOM_A', 'Tòa A') RETURNING id").query(Long.class).single();
        type = db.sql("INSERT INTO room_types (code, name, capacity) VALUES ('R4', 'Phòng 4 người', 4) RETURNING id")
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

    long room(String number) {
        return db.sql("INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender) VALUES (?, ?, 1, ?, 'MALE') RETURNING id")
                .params(building, type, number).query(Long.class).single();
    }

    boolean indexExists() {
        return db.sql("SELECT count(*) FROM pg_indexes WHERE schemaname = ? AND indexname = 'ux_rooms_building_number_ci'")
                .param(SCHEMA).query(Long.class).single() > 0;
    }

    @Test
    void duplicatePair_stopsMigrationAndNamesIt() {
        room("A101");
        long lower = room("a101");
        room("A102");

        assertThatThrownBy(() -> flyway("23").migrate())
                .hasStackTraceContaining("DOM_A")
                .hasStackTraceContaining("a101")
                .hasStackTraceContaining("A101");
        assertThat(indexExists()).isFalse();

        db.sql("DELETE FROM rooms WHERE id = ?").param(lower).update();
        flyway("23").repair();
        flyway("23").migrate();
        assertThat(indexExists()).isTrue();
    }
}
