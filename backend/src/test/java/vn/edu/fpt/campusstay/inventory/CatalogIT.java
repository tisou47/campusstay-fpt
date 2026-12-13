package vn.edu.fpt.campusstay.inventory;

import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatalogIT extends InventoryTestBase {

    private static String roomTypeJson(int capacity, String name) {
        return """
                {"code":"R4","name":"%s","capacity":%d,"hasAirConditioner":true,"description":"Có điều hòa",
                 "elecQuotaKwhPerRoomTerm":250.5,"waterQuotaM3PerRoomTerm":15,"active":true}""".formatted(name, capacity);
    }

    @Test
    void editCapacity_whenRoomsExist_returns409CapacityLocked() throws Exception {
        long type = createRoomType("R4", 4);
        createRoom(createBuilding("DOM_A"), type, 1, "101");

        putJson("/room-types/" + type, roomTypeJson(6, "Phòng 4")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAPACITY_LOCKED"));
        putJson("/room-types/" + type, roomTypeJson(4, "Phòng 4 người")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Phòng 4 người"))
                .andExpect(jsonPath("$.elecQuotaKwhPerRoomTerm").value(250.5)).andExpect(jsonPath("$.waterQuotaM3PerRoomTerm").value(15))
                .andExpect(jsonPath("$.roomCount").value(1));
    }

    @Test
    void editCapacity_whenNoRooms_isAllowed() throws Exception {
        long type = createRoomType("R4", 4);

        putJson("/room-types/" + type, roomTypeJson(6, "Phòng 6")).andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(6));
    }

    @Test
    void deleteBuildingOrRoomType_inUse_returns409InUse() throws Exception {
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);
        long room = createRoom(building, type, 1, "101");

        deleteJson("/buildings/" + building).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));
        deleteJson("/room-types/" + type).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));

        deleteJson("/rooms/" + room).andExpect(status().isNoContent());
        deleteJson("/buildings/" + building).andExpect(status().isNoContent());
        deleteJson("/room-types/" + type).andExpect(status().isNoContent());
    }

    @Test
    void duplicateBuildingCode_returns409() throws Exception {
        createBuilding("DOM_A");

        postJson("/buildings", """
                {"code":"DOM_A","name":"Trùng"}""").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
    }

    @Test
    void lowercaseCode_isRejected() throws Exception {
        postJson("/buildings", """
                {"code":"dom a","name":"Sai mã"}""").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.code").exists());
    }

    @Test
    void unknownBuilding_returns404() throws Exception {
        getJson("/buildings/999").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
