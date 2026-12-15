package vn.edu.fpt.campusstay.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PermissionIT extends InventoryTestBase {

    private static final String BUILDING = """
            {"code":"DOM_X","name":"Tòa X"}""";
    // Same values as the defaults, so the shared settings table is left as it was.
    private static final String SETTINGS = """
            {"HOLD_HOURS":24}""";

    private ResultActions as(String token, String method, String path, String json) throws Exception {
        var request = switch (method) {
            case "GET" -> get(API + path);
            case "POST" -> post(API + path);
            default -> put(API + path);
        };
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(request.header("Authorization", token));
    }

    // R5: TC-049
    @Test
    void staffReads_butCannotWrite() throws Exception {
        String staff = bearer(Role.DORM_STAFF);
        long building = createBuilding("DOM_A");

        as(staff, "GET", "/buildings", null).andExpect(status().isOk());
        as(staff, "GET", "/buildings/" + building + "/floor-plan", null).andExpect(status().isOk());
        as(staff, "GET", "/settings", null).andExpect(status().isOk());
        as(staff, "GET", "/terms", null).andExpect(status().isOk());
        as(staff, "POST", "/buildings", BUILDING).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        as(staff, "PUT", "/settings", SETTINGS).andExpect(status().isForbidden());
        as(staff, "POST", "/terms", TermIT.fall2026()).andExpect(status().isForbidden());
    }

    @Test
    void accountantEditsSettings_butNotRooms() throws Exception {
        String accountant = bearer(Role.ACCOUNTANT);
        long building = createBuilding("DOM_A");
        long type = createRoomType("R4", 4);

        as(accountant, "PUT", "/settings", SETTINGS).andExpect(status().isOk());
        as(accountant, "POST", "/buildings", BUILDING).andExpect(status().isForbidden());
        as(accountant, "POST", "/rooms", """
                {"buildingId":%d,"roomTypeId":%d,"floor":1,"roomNumber":"101","gender":"MALE"}"""
                .formatted(building, type)).andExpect(status().isForbidden());
    }

    @Test
    void superAdminAloneCannotWriteBusinessData() throws Exception {
        String admin = bearer(Role.SUPER_ADMIN);

        as(admin, "GET", "/buildings", null).andExpect(status().isOk());
        as(admin, "POST", "/buildings", BUILDING).andExpect(status().isForbidden());
        as(admin, "PUT", "/settings", SETTINGS).andExpect(status().isForbidden());
    }

    @Test
    void studentCannotRead() throws Exception {
        as(bearer(Role.STUDENT), "GET", "/buildings", null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
