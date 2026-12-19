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

    // R5: TC-145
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

    // R5: TC-047
    @Test
    void negativePriceOrUnknownRoomType_isRejected() throws Exception {
        long r4 = createRoomType("R4", 4);
        long term = term(TermIT.fall2026());

        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":%d,"price":-1}]""".formatted(r4)).andExpect(status().isBadRequest());
        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":999,"price":1}]""").andExpect(status().isNotFound());
    }

    private long pricedR4Term(long r4) throws Exception {
        long term = term(TermIT.spring2027());
        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":%d,"price":1500000}]""".formatted(r4)).andExpect(status().isOk());
        return term;
    }

    @Test
    void clearPrice_removesIt() throws Exception {
        long r4 = createRoomType("R4", 4);
        long term = pricedR4Term(r4);

        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":%d,"price":null}]""".formatted(r4)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].price").value(org.hamcrest.Matchers.nullValue()));
        var row = jdbc.sql("""
                        SELECT before_state::text AS b, after_state::text AS a FROM audit_log
                        WHERE action = 'TERM_PRICE_UPDATE' ORDER BY id DESC LIMIT 1""").query().singleRow();
        org.assertj.core.api.Assertions.assertThat(row).containsEntry("b", "{\"R4\": 1500000}").containsEntry("a", "{\"R4\": null}");
    }

    @Test
    void clearPrice_withApplication_returns409() throws Exception {
        long r4 = createRoomType("R4", 4);
        long term = pricedR4Term(r4);
        // Mã riêng: InventoryTestBase không xóa bảng students, SE180001 có thể còn từ test khác.
        long student = jdbc.sql("""
                        INSERT INTO students (student_code, email, full_name, gender, cohort, major)
                        VALUES ('SE189409', 'se189409@fpt.edu.vn', 'Sinh viên A', 'MALE', 'K18', 'SE') RETURNING id""")
                .query(Long.class).single();
        jdbc.sql("""
                        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, created_at)
                        VALUES (?, ?, ?, 'MALE', 'NEW', 'CANCELLED', now(), now())""").params(student, term, r4).update();

        putJson("/terms/" + term + "/prices", """
                [{"roomTypeId":%d,"price":null}]""".formatted(r4)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRICE_IN_USE"));
        getJson("/terms/" + term + "/prices").andExpect(jsonPath("$[0].price").value(1500000));
    }

    @Test
    void nullElement_returns400() throws Exception {
        long term = term(TermIT.spring2027());
        putJson("/terms/" + term + "/prices", "[null]").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
