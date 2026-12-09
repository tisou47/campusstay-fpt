package vn.edu.fpt.campusstay.inventory;

import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TermPriceIT extends InventoryTestBase {

    private long term(String json) throws Exception {
        return id(postJson("/terms", json).andExpect(status().isCreated()));
    }

    @Test
    void copyPrices_overwritesTargetAndLeavesSourceUntouched() throws Exception {
        long r4 = createRoomType("R4", 4);
        long r6 = createRoomType("R6", 6);
        long r8 = createRoomType("R8", 8);
        long source = term(TermIT.fall2026());
        long target = term(TermIT.spring2027());
        putJson("/terms/" + source + "/prices", """
                [{"roomTypeId":%d,"price":1000000},{"roomTypeId":%d,"price":800000}]""".formatted(r4, r6))
                .andExpect(status().isOk());
        putJson("/terms/" + target + "/prices", """
                [{"roomTypeId":%d,"price":5},{"roomTypeId":%d,"price":700000}]""".formatted(r4, r8))
                .andExpect(status().isOk());

        postJson("/terms/" + target + "/prices/copy-from/" + source, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.copied").value(2));

        getJson("/terms/" + target + "/prices").andExpect(status().isOk())
                .andExpect(jsonPath("$[*].roomTypeCode").value(contains("R4", "R6", "R8")))
                .andExpect(jsonPath("$[*].price").value(contains(1000000, 800000, 700000)));
        getJson("/terms/" + source + "/prices").andExpect(status().isOk())
                .andExpect(jsonPath("$[*].price").value(contains(1000000, 800000, null)));
    }

    @Test
    void putPrices_thenOpen_succeeds() throws Exception {
        long r4 = createRoomType("R4", 4);
        createRoom(createBuilding("DOM_A"), r4, 1, "101");
        long term = term(TermIT.spring2027());

        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":%d,"price":1500000}]""".formatted(r4)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].price").value(1500000));
        postJson("/terms/" + term + "/status", "{\"status\":\"OPEN\"}").andExpect(status().isOk());
        // still editable while OPEN
        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":%d,"price":1600000}]""".formatted(r4)).andExpect(status().isOk());
    }

    @Test
    void pricesOnClosedTerm_returns409() throws Exception {
        long r4 = createRoomType("R4", 4);
        long source = term(TermIT.fall2026());
        long closed = term(TermIT.spring2027());
        for (String s : new String[]{"OPEN", "ACTIVE", "CLOSED"}) {
            postJson("/terms/" + closed + "/status", "{\"status\":\"" + s + "\"}").andExpect(status().isOk());
        }

        putJson("/terms/" + closed + "/prices", """
                [{"roomTypeId":%d,"price":1}]""".formatted(r4))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERM_NOT_EDITABLE"));
        postJson("/terms/" + closed + "/prices/copy-from/" + source, "")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERM_NOT_EDITABLE"));
        postJson("/terms/" + source + "/prices/copy-from/" + source, "")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SAME_TERM"));
    }

    @Test
    void negativePriceOrUnknownRoomType_isRejected() throws Exception {
        long r4 = createRoomType("R4", 4);
        long term = term(TermIT.fall2026());

        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":%d,"price":-1}]""".formatted(r4)).andExpect(status().isBadRequest());
        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":999,"price":1}]""").andExpect(status().isNotFound());
    }
}
