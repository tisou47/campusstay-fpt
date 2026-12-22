package vn.edu.fpt.campusstay.asset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What a room type should have, and what happens to a catalog item some room holds (spec §4.2 rules 1 and 2). */
class RoomTypeItemsIT extends OperationsTestBase {

    long room;
    long fan;
    String path;

    @BeforeEach
    void aRoomWithoutAFan() {
        room = room(r4, "101", Gender.MALE);
        fan = jdbc.sql("""
                INSERT INTO inspection_items (code, name, category, scope, sort_order, damage_price)
                VALUES ('FAN', 'Quạt', 'Thiết bị', 'SHARED', 30, 400000) RETURNING id""").query(Long.class).single();
        path = "/admin/room-types/" + r4 + "/items";
    }

    long item(String code) {
        return jdbc.sql("SELECT id FROM inspection_items WHERE code = ?").param(code).query(Long.class).single();
    }

    long assets() {
        return jdbc.sql("SELECT count(*) FROM room_assets WHERE removed_at IS NULL").query(Long.class).single();
    }

    @Test
    void changingTheListLeavesRoomsAlone() throws Exception {
        long before = assets();
        call(manager, "PUT", path, "{\"itemIds\":[%d,%d]}".formatted(fan, item("BED"))).andExpect(status().isNoContent());
        call(staff, "GET", path, null).andExpect(status().isOk()).andExpect(jsonPath("$", contains((int) item("BED"), (int) fan)));
        assertThat(assets()).isEqualTo(before);
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'ROOM_TYPE_ITEMS_UPDATE'").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void applyAddsOnlyWhatIsMissing_andTwiceAddsNothing() throws Exception {
        room(r4, "102", Gender.MALE); // made after the fan, so it has one
        room(r2, "201", Gender.MALE);
        jdbc.sql("UPDATE room_assets SET removed_at = now() WHERE id = ?").param(asset(room, "B1", "BED")).update();
        call(manager, "PUT", path, "{\"itemIds\":[%d,%d]}".formatted(fan, item("BED")));
        long before = assets();
        call(manager, "POST", path + "/apply", null).andExpect(status().isOk()).andExpect(jsonPath("$.added").value(2));
        assertThat(assets()).isEqualTo(before + 2);
        assertThat(jdbc.sql("SELECT count(*) FROM room_asset_events WHERE kind = 'ADDED'").query(Long.class).single()).isEqualTo(2);
        call(manager, "POST", path + "/apply", null).andExpect(jsonPath("$.added").value(0));
        assertThat(assets()).isEqualTo(before + 2);
    }

    @Test
    void unknownItem() throws Exception {
        call(manager, "PUT", path, "{\"itemIds\":[999999]}").andExpect(status().isNotFound());
        call(manager, "PUT", "/admin/room-types/999999/items", "{\"itemIds\":[]}").andExpect(status().isNotFound());
        call(manager, "PUT", path, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void itemInUse() throws Exception {
        String bed = "/admin/inspection-items/" + item("BED");
        String json = "{\"code\":\"BED\",\"name\":\"%s\",\"sortOrder\":1,\"damagePrice\":%d,\"scope\":\"%s\",\"category\":\"Nội thất\"}";
        call(manager, "DELETE", bed, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
        call(manager, "PUT", bed, json.formatted("Giường", 1_500_000, "SHARED")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));
        call(manager, "PUT", bed, json.formatted("Giường tầng", 1_600_000, "PERSONAL")).andExpect(status().isOk());
        for (String label : List.of("B1", "B2", "B3", "B4")) {
            jdbc.sql("UPDATE room_assets SET removed_at = now() WHERE id = ?").param(asset(room, label, "BED")).update();
        }
        call(manager, "DELETE", bed, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE")); // history
        call(manager, "DELETE", "/admin/inspection-items/" + fan, null).andExpect(status().isNoContent());
    }
}
