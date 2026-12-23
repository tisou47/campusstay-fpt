package vn.edu.fpt.campusstay.asset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The register of a room (spec 2026-12-22-tai-san-phong §4.2). The catalog has 4 personal and {@link #shared} shared items. */
class RoomAssetIT extends OperationsTestBase {

    long shared;
    long type4;

    @BeforeEach
    void types() throws Exception {
        shared = count("SELECT count(*) FROM inspection_items WHERE active AND scope = 'SHARED'");
        type4 = type("T4", 4, true);
    }

    long item(String code) {
        return jdbc.sql("SELECT id FROM inspection_items WHERE code = ?").param(code).query(Long.class).single();
    }

    long bedId(long room, String label) {
        return jdbc.sql("SELECT id FROM bed_spaces WHERE room_id = ? AND label = ?").params(room, label).query(Long.class).single();
    }

    long live(long room) {
        return count("SELECT count(*) FROM room_assets WHERE room_id = ? AND removed_at IS NULL", room);
    }

    long type(String code, int capacity, boolean ac) throws Exception {
        return id(call(manager, "POST", "/admin/room-types", """
                {"code":"%s","name":"Loại %s","capacity":%d,"hasAirConditioner":%s,"elecQuotaKwhPerRoomTerm":1,
                 "waterQuotaM3PerRoomTerm":1,"active":true}""".formatted(code, code, capacity, ac)).andExpect(status().isCreated()));
    }

    long newRoom(String number) throws Exception {
        return id(call(manager, "POST", "/admin/rooms", """
                {"buildingId":%d,"roomTypeId":%d,"floor":1,"roomNumber":"%s","gender":"MALE"}"""
                .formatted(buildingA, type4, number)).andExpect(status().isCreated()));
    }

    ResultActions edit(long room, long type, String note) throws Exception {
        return call(manager, "PUT", "/admin/rooms/" + room, """
                {"roomTypeId":%d,"floor":1,"roomNumber":"901","gender":"MALE","status":"ACTIVE","note":"%s"}""".formatted(type, note));
    }

    ResultActions add(long room, long item, Long bed) throws Exception {
        return call(manager, "POST", "/admin/rooms/" + room + "/assets", "{\"itemId\":%d,\"bedSpaceId\":%s}".formatted(item, bed));
    }

    ResultActions condition(String token, long asset, String condition, String reason) throws Exception {
        return call(token, "POST", "/admin/assets/" + asset + "/condition",
                "{\"condition\":\"%s\",\"reason\":\"%s\"}".formatted(condition, reason));
    }

    ResultActions remove(String token, long asset, String reason) throws Exception {
        return call(token, "POST", "/admin/assets/" + asset + "/remove", "{\"reason\":\"%s\"}".formatted(reason));
    }

    @Test
    void newRoomsAreFilled() throws Exception {
        long room = newRoom("901");
        assertThat(live(room)).isEqualTo(4 * 4 + shared);
        call(staff, "GET", "/admin/rooms/" + room + "/assets", null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize((int) (16 + shared))))
                .andExpect(jsonPath("$[0].itemCode").value("BED")).andExpect(jsonPath("$[0].bedLabel").value("B1"))
                .andExpect(jsonPath("$[0].code").value(org.hamcrest.Matchers.matchesPattern("TS-\\d{6}")))
                .andExpect(jsonPath("$[0].roomLabel").value("DOM_A-901")).andExpect(jsonPath("$[0].condition").value("OK"));

        call(manager, "POST", "/admin/rooms/bulk", """
                {"buildingId":%d,"roomTypeId":%d,"floor":2,"from":201,"to":203,"gender":"MALE"}""".formatted(buildingA, type4))
                .andExpect(status().is2xxSuccessful());
        assertThat(count("SELECT count(*) FROM room_assets a JOIN rooms r ON r.id = a.room_id WHERE r.floor = 2"))
                .isEqualTo(3 * (16 + shared));
    }

    @Test
    void aTypeWithoutAirConditionerStartsWithoutOne() throws Exception {
        type4 = type("FAN", 2, false);
        assertThat(count("SELECT count(*) FROM room_assets WHERE room_id = ? AND item_id = ?", newRoom("901"), item("AIR_CON"))).isZero();
    }

    @Test
    void changingTheTypeAddsWhatIsMissing() throws Exception {
        long room = newRoom("901");
        long door = asset(room, null, "DOOR");
        remove(manager, door, "Đã tháo đi").andExpect(status().isNoContent());
        edit(room, type4, "ghi chú").andExpect(status().isOk());
        assertThat(live(room)).isEqualTo(15 + shared); // a note never brings a removed thing back

        long type6 = type("T6", 6, true);
        long keep = asset(room, "B1", "BED");
        edit(room, type6, "").andExpect(status().isOk());
        assertThat(live(room)).isEqualTo(6 * 4 + shared);
        assertThat(asset(room, "B1", "BED")).isEqualTo(keep);

        edit(room, type4, "").andExpect(status().isOk());
        assertThat(live(room)).isEqualTo(4 * 4 + shared);
        call(manager, "DELETE", "/admin/rooms/" + room, null).andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM room_assets")).isZero();
    }

    @Test
    void addChecksThePlace() throws Exception {
        long room = newRoom("901");
        long other = newRoom("902");
        for (ResultActions r : List.of(add(room, item("BED"), null), add(room, item("BED"), bedId(other, "B1")),
                add(room, item("DOOR"), bedId(room, "B1")))) {
            r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_POSITION"));
        }
        add(room, item("BED"), bedId(room, "B1")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ASSET_EXISTS"));
        add(room, item("DOOR"), null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ASSET_EXISTS"));
        add(999_999, item("DOOR"), null).andExpect(status().isNotFound());
        add(room, 999_999, null).andExpect(status().isNotFound());
    }

    @Test
    void addingTwiceAtOnce() throws Exception {
        long room = newRoom("901");
        remove(manager, asset(room, null, "DOOR"), "Đã tháo đi");
        long door = item("DOOR");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier start = new CyclicBarrier(2);
            List<Future<Integer>> both = List.of(1, 2).stream().map(i -> pool.submit(() -> {
                start.await();
                return add(room, door, null).andReturn().getResponse().getStatus();
            })).toList();
            assertThat(List.of(both.get(0).get(30, TimeUnit.SECONDS), both.get(1).get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(live(room)).isEqualTo(16 + shared);
    }

    @Test
    void conditionNeedsAReason() throws Exception {
        long desk = asset(newRoom("901"), "B1", "DESK");
        condition(staff, desk, "DAMAGED", " abcd ").andExpect(status().isBadRequest());
        condition(staff, desk, "DAMAGED", "a".repeat(501)).andExpect(status().isBadRequest());
        condition(staff, desk, "DAMAGED", "Gãy chân bàn").andExpect(status().isOk()).andExpect(jsonPath("$.condition").value("DAMAGED"));
        condition(staff, desk, "DAMAGED", "Gãy chân bàn").andExpect(status().isOk());
        call(staff, "GET", "/admin/assets/" + desk + "/events", null).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].kind").value("CONDITION")).andExpect(jsonPath("$[1].fromCondition").value("OK"))
                .andExpect(jsonPath("$[1].toCondition").value("DAMAGED")).andExpect(jsonPath("$[1].source").value("MANUAL"))
                .andExpect(jsonPath("$[1].note").value("Gãy chân bàn")).andExpect(jsonPath("$[1].actorLabel").isNotEmpty());
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'ROOM_ASSET_CONDITION'")).isEqualTo(1);
    }

    @Test
    void removedAssetsKeepTheirHistory() throws Exception {
        long room = newRoom("901");
        long door = asset(room, null, "DOOR");
        remove(manager, door, "abc").andExpect(status().isBadRequest());
        remove(manager, door, "Đã tháo đi").andExpect(status().isNoContent());
        call(staff, "GET", "/admin/rooms/" + room + "/assets", null).andExpect(jsonPath("$[?(@.itemCode == 'DOOR')]", hasSize(0)));
        call(staff, "GET", "/admin/assets/" + door + "/events", null).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].kind").value("REMOVED"));
        condition(staff, door, "MISSING", "Không thấy").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_REMOVED"));
        remove(manager, door, "Đã tháo đi").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ASSET_REMOVED"));
        assertThat(id(add(room, item("DOOR"), null).andExpect(status().isCreated()))).isNotEqualTo(door);
        assertThat(count("SELECT count(*) FROM audit_log WHERE action IN ('ROOM_ASSET_ADD', 'ROOM_ASSET_REMOVE')")).isEqualTo(2);
    }

    @Test
    void searchFilters() throws Exception {
        long room = newRoom("901");
        newRoom("902");
        condition(staff, asset(room, "B2", "DESK"), "DAMAGED", "Gãy chân bàn");
        String path = "/admin/assets?";
        call(staff, "GET", path + "size=10", null).andExpect(jsonPath("$.total").value(2 * (16 + shared)))
                .andExpect(jsonPath("$.items", hasSize(10)));
        call(staff, "GET", path + "itemId=" + item("DESK"), null).andExpect(jsonPath("$.total").value(8));
        call(staff, "GET", path + "condition=DAMAGED", null).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].roomLabel").value("DOM_A-901")).andExpect(jsonPath("$.items[0].bedLabel").value("B2"));
        call(staff, "GET", path + "buildingId=" + (buildingA + 1), null).andExpect(jsonPath("$.total").value(0));
        jdbc.sql("UPDATE inspection_items SET active = FALSE WHERE code = 'DESK'").update();
        call(staff, "GET", path + "condition=DAMAGED", null).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void roles() throws Exception {
        long room = newRoom("901");
        long door = asset(room, null, "DOOR");
        remove(staff, door, "Đã tháo đi").andExpect(status().isForbidden());
        call(staff, "POST", "/admin/rooms/" + room + "/assets", "{\"itemId\":%d}".formatted(item("DOOR"))).andExpect(status().isForbidden());
        call(staff, "PUT", "/admin/room-types/" + type4 + "/items", "{\"itemIds\":[]}").andExpect(status().isForbidden());
        call(staff, "POST", "/admin/room-types/" + type4 + "/items/apply", null).andExpect(status().isForbidden());
        String student = token(student("SE180001", Gender.MALE));
        for (String who : List.of(bearer(Role.SUPER_ADMIN), student)) {
            call(who, "GET", "/admin/assets", null).andExpect(status().isForbidden());
            call(who, "GET", "/admin/rooms/" + room + "/assets", null).andExpect(status().isForbidden());
            call(who, "GET", "/admin/assets/" + door + "/events", null).andExpect(status().isForbidden());
            call(who, "GET", "/admin/room-types/" + type4 + "/items", null).andExpect(status().isForbidden());
            condition(who, door, "MISSING", "Không thấy").andExpect(status().isForbidden());
        }
    }
}
