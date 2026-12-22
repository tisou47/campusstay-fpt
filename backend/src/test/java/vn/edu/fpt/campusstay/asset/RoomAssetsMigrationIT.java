package vn.edu.fpt.campusstay.asset;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import vn.edu.fpt.campusstay.IntegrationTest;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V32 gives every room that already exists the register of its type (spec 2026-12-22-tai-san-phong §4.3). */
class RoomAssetsMigrationIT extends IntegrationTest {

    static final String SCHEMA = "room_assets_check";

    @Autowired DataSource dataSource;
    @Autowired JdbcClient shared;

    Connection conn;
    JdbcClient db;
    long acRoom;
    long fanRoom;

    @BeforeEach
    void fromV31() throws Exception {
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
        migrate("31");
        conn = dataSource.getConnection();
        conn.createStatement().execute("SET search_path TO " + SCHEMA);
        db = JdbcClient.create(new SingleConnectionDataSource(conn, true));
        long building = db.sql("INSERT INTO buildings (code, name) VALUES ('DOM_A', 'Tòa A') RETURNING id").query(Long.class).single();
        acRoom = room(building, "R4", 4, true, "101");
        fanRoom = room(building, "R8", 8, false, "102");
        migrate("32");
    }

    @AfterEach
    void drop() throws Exception {
        conn.createStatement().execute("RESET search_path"); // the pool hands this connection to later tests
        conn.close();
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
    }

    void migrate(String target) {
        Flyway.configure().dataSource(dataSource).schemas(SCHEMA).locations("classpath:db/migration").target(target).load().migrate();
    }

    long room(long building, String type, int beds, boolean ac, String number) {
        long t = db.sql("INSERT INTO room_types (code, name, capacity, has_air_conditioner) VALUES (?, ?, ?, ?) RETURNING id")
                .params(type, type, beds, ac).query(Long.class).single();
        long r = db.sql("INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender) VALUES (?, ?, 1, ?, 'MALE') RETURNING id")
                .params(building, t, number).query(Long.class).single();
        db.sql("INSERT INTO bed_spaces (room_id, label) SELECT ?, 'B' || n FROM generate_series(1, ?) n").params(r, beds).update();
        return r;
    }

    long count(String sql, Object... params) {
        return db.sql("SELECT count(*) FROM room_assets a JOIN inspection_items i ON i.id = a.item_id WHERE " + sql).params(params)
                .query(Long.class).single();
    }

    @Test
    void fanRoomsHaveNoAirConditioner() {
        assertThat(count("a.room_id = ? AND i.code = 'AIR_CON'", acRoom)).isEqualTo(1);
        assertThat(count("a.room_id = ? AND i.code = 'AIR_CON'", fanRoom)).isZero();
    }

    @Test
    void personalPerBedSharedPerRoom() {
        assertThat(count("a.room_id = ?", acRoom)).isEqualTo(4 * 4 + 13);
        assertThat(count("a.room_id = ? AND (a.bed_space_id IS NULL) <> (i.scope = 'SHARED')", acRoom)).isZero();
        assertThat(count("a.condition <> 'OK' OR a.removed_at IS NOT NULL")).isZero();
    }

    @Test
    void inactiveItemsAreLeftOut() {
        assertThat(count("NOT i.active")).isZero();
    }

    @Test
    void eachAssetHasOneAddedEvent() {
        assertThat(db.sql("""
                        SELECT count(*) FROM room_assets a WHERE (SELECT count(*) FROM room_asset_events e WHERE e.asset_id = a.id
                            AND e.kind = 'ADDED' AND e.source = 'MANUAL' AND e.actor_id IS NULL) <> 1""")
                .query(Long.class).single()).isZero();
    }

    @Test
    void noDuplicatePlace() {
        for (String code : new String[] {"BED", "DOOR"}) {
            String again = "INSERT INTO room_assets (room_id, bed_space_id, item_id) SELECT room_id, bed_space_id, item_id"
                    + " FROM room_assets WHERE id = ?";
            long id = db.sql("SELECT min(a.id) FROM room_assets a JOIN inspection_items i ON i.id = a.item_id WHERE i.code = ?")
                    .param(code).query(Long.class).single();
            assertThatThrownBy(() -> db.sql(again).param(id).update()).isInstanceOf(DuplicateKeyException.class);
            db.sql("UPDATE room_assets SET removed_at = now() WHERE id = ?").param(id).update();
            assertThat(db.sql(again).param(id).update()).isEqualTo(1);
        }
    }
}
