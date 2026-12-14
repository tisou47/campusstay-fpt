package vn.edu.fpt.campusstay.inventory;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomIT extends InventoryTestBase {

    @Test
    void createRoom_generatesBedsB1toBn() throws Exception {
        long room = createRoom(createBuilding("DOM_A"), createRoomType("R4", 4), 1, "101");

        getJson("/rooms/" + room).andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("DOM_A-101"))
                .andExpect(jsonPath("$.beds[*].label").value(contains("B1", "B2", "B3", "B4")))
                .andExpect(jsonPath("$.beds[*].status").value(contains("ACTIVE", "ACTIVE", "ACTIVE", "ACTIVE")));
    }

    @Test
    void changeRoomType_growsAndShrinksBeds() throws Exception {
        long r4 = createRoomType("R4", 4);
        long r6 = createRoomType("R6", 6);
        long r2 = createRoomType("R2", 2);
        long room = createRoom(createBuilding("DOM_A"), r4, 1, "101");

        putJson("/rooms/" + room, roomJson(r6, 1, "101")).andExpect(status().isOk())
                .andExpect(jsonPath("$.beds[*].label").value(contains("B1", "B2", "B3", "B4", "B5", "B6")));
        putJson("/rooms/" + room, roomJson(r2, 1, "101")).andExpect(status().isOk())
                .andExpect(jsonPath("$.beds[*].label").value(contains("B1", "B2")));
        assertThat(jdbc.sql("SELECT count(*) FROM bed_spaces").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void changeRoomType_sameCapacity_keepsBedsAndStatuses() throws Exception {
        long r4 = createRoomType("R4", 4);
        long r4fan = createRoomType("R4_FAN", 4);
        long room = createRoom(createBuilding("DOM_A"), r4, 1, "101");
        List<Integer> bedIds = read(getJson("/rooms/" + room), "$.beds[*].id");
        patchJson("/beds/" + bedIds.get(1), """
                {"status":"MAINTENANCE","note":"Hỏng giường"}""").andExpect(status().isOk());

        putJson("/rooms/" + room, roomJson(r4fan, 1, "101")).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomTypeCode").value("R4_FAN"))
                .andExpect(jsonPath("$.beds[*].id").value(contains(bedIds.toArray())))
                .andExpect(jsonPath("$.beds[1].status").value("MAINTENANCE"))
                .andExpect(jsonPath("$.beds[1].note").value("Hỏng giường"));
    }

    @Test
    void bulkCreate_withOneDuplicate_createsNothing() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);
        createRoom(building, type, 1, "105");

        postJson("/rooms/bulk", """
                {"buildingId":%d,"floor":1,"from":101,"to":110,"roomTypeId":%d,"gender":"MALE"}"""
                .formatted(building, type))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ROOM_NUMBER"))
                .andExpect(jsonPath("$.details.roomNumbers").value(contains("105")));
        assertThat(jdbc.sql("SELECT count(*) FROM rooms").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void bulkCreate_createsRoomsWithPrefixAndBeds() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);

        postJson("/rooms/bulk", """
                {"buildingId":%d,"floor":2,"from":1,"to":3,"roomTypeId":%d,"gender":"FEMALE","prefix":"A2"}"""
                .formatted(building, type))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(3));
        getJson("/rooms?buildingId=" + building).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[*].roomNumber").value(contains("A21", "A22", "A23")));
        assertThat(jdbc.sql("SELECT count(*) FROM bed_spaces").query(Long.class).single()).isEqualTo(12);
    }

    @Test
    void bulkCreate_invalidRange_returns422() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);

        for (String range : List.of("\"from\":110,\"to\":101", "\"from\":1,\"to\":201", "\"from\":0,\"to\":2147483647")) {
            postJson("/rooms/bulk", """
                    {"buildingId":%d,"floor":1,%s,"roomTypeId":%d,"gender":"MALE"}"""
                    .formatted(building, range, type))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("INVALID_RANGE"));
        }
        assertThat(jdbc.sql("SELECT count(*) FROM rooms").query(Long.class).single()).isZero();
    }

    @Test
    void malformedQueryOrPathValue_returns400() throws Exception {
        for (String path : List.of("/rooms?gender=X", "/rooms?page=abc", "/rooms/abc")) {
            getJson(path)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
    }

    @Test
    void duplicateRoomNumber_returns409() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);
        createRoom(building, type, 1, "101");

        postJson("/rooms", """
                {"buildingId":%d,"roomTypeId":%d,"floor":1,"roomNumber":"101","gender":"MALE"}"""
                .formatted(building, type))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ROOM_NUMBER"));
    }

    @Test
    void createRoom_sameNumberOtherCase_returns409() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);
        createRoom(building, type, 1, "A101");
        long other = createRoom(building, type, 1, "A105");

        postJson("/rooms", """
                {"buildingId":%d,"roomTypeId":%d,"floor":1,"roomNumber":"a101","gender":"MALE"}"""
                .formatted(building, type))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ROOM_NUMBER"));
        postJson("/rooms/bulk", """
                {"buildingId":%d,"floor":1,"from":101,"to":102,"roomTypeId":%d,"gender":"MALE","prefix":"a"}"""
                .formatted(building, type))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ROOM_NUMBER"));
        putJson("/rooms/" + other, roomJson(type, 1, "a101"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ROOM_NUMBER"));
        assertThat(jdbc.sql("SELECT count(*) FROM rooms").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void floorPlan_groupsByFloorWithBedCounts() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);
        createRoom(building, type, 2, "201");
        long room = createRoom(building, type, 1, "101");
        createRoom(building, type, 1, "102");
        List<Integer> bedIds = read(getJson("/rooms/" + room), "$.beds[*].id");
        patchJson("/beds/" + bedIds.get(0), """
                {"status":"STAFF_ONLY"}""").andExpect(status().isOk());

        getJson("/buildings/" + building + "/floor-plan").andExpect(status().isOk())
                .andExpect(jsonPath("$.floors[*].floor").value(contains(1, 2)))
                .andExpect(jsonPath("$.floors[0].rooms[*].roomNumber").value(contains("101", "102")))
                .andExpect(jsonPath("$.totalBeds").value(12))
                .andExpect(jsonPath("$.activeBeds").value(11))
                .andExpect(jsonPath("$.staffOnlyBeds").value(1))
                .andExpect(jsonPath("$.maintenanceBeds").value(0));
    }

    @Test
    void deleteRoom_removesItsBeds() throws Exception {
        long room = createRoom(createBuilding("DOM_A"), createRoomType("R4", 4), 1, "101");

        deleteJson("/rooms/" + room).andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT count(*) FROM bed_spaces").query(Long.class).single()).isZero();
    }
}
