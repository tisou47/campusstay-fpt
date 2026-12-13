package vn.edu.fpt.campusstay.inventory;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.auth.Role;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Starts every test from empty inventory tables and calls the admin API as a dorm manager. */
abstract class InventoryTestBase extends IntegrationTest {

    static final String API = "/api/v1/admin";

    @Autowired
    JdbcClient jdbc;

    String manager;

    @BeforeEach
    void resetInventory() {
        jdbc.sql("TRUNCATE term_room_prices, academic_terms, bed_spaces, rooms, room_types, buildings RESTART IDENTITY CASCADE")
                .update();
        manager = bearer(Role.DORM_MANAGER);
    }

    ResultActions getJson(String path) throws Exception {
        return mvc.perform(get(API + path).header("Authorization", manager));
    }

    ResultActions postJson(String path, String json) throws Exception {
        return mvc.perform(post(API + path).header("Authorization", manager)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    ResultActions putJson(String path, String json) throws Exception {
        return mvc.perform(put(API + path).header("Authorization", manager)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    ResultActions patchJson(String path, String json) throws Exception {
        return mvc.perform(patch(API + path).header("Authorization", manager)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    ResultActions deleteJson(String path) throws Exception {
        return mvc.perform(delete(API + path).header("Authorization", manager));
    }

    static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    long createBuilding(String code) throws Exception {
        return id(postJson("/buildings", """
                {"code":"%s","name":"Tòa %s","active":true}""".formatted(code, code)).andExpect(status().isCreated()));
    }

    long createRoomType(String code, int capacity) throws Exception {
        return id(postJson("/room-types", """
                {"code":"%s","name":"Phòng %d","capacity":%d,"hasAirConditioner":true,
                 "elecQuotaKwhPerRoomTerm":200,"waterQuotaM3PerRoomTerm":12,"active":true}"""
                .formatted(code, capacity, capacity)).andExpect(status().isCreated()));
    }

    long createRoom(long buildingId, long roomTypeId, int floor, String number) throws Exception {
        return id(postJson("/rooms", """
                {"buildingId":%d,"roomTypeId":%d,"floor":%d,"roomNumber":"%s","gender":"MALE"}"""
                .formatted(buildingId, roomTypeId, floor, number)).andExpect(status().isCreated()));
    }

    String roomJson(long roomTypeId, int floor, String number) {
        return """
                {"roomTypeId":%d,"floor":%d,"roomNumber":"%s","gender":"MALE","status":"ACTIVE"}"""
                .formatted(roomTypeId, floor, number);
    }
}
