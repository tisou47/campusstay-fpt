package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.common.Gender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec §3.1 and test 13: the inspection catalog. */
class InspectionItemIT extends OperationsTestBase {

    static final String ITEMS = "/admin/inspection-items";

    @Test
    void seededCatalog_listedInOrder_andManagerCrud() throws Exception {
        call(staff, "GET", ITEMS, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(9)))
                .andExpect(jsonPath("$[0].code").value("BED"))
                .andExpect(jsonPath("$[0].damagePrice").value(1500000));
        long id = id(call(manager, "POST", ITEMS, """
                {"code":"CURTAIN","name":"Rèm","sortOrder":10,"damagePrice":250000,"active":true}""")
                .andExpect(status().isCreated()));
        call(manager, "POST", ITEMS, """
                {"code":"CURTAIN","name":"Rèm 2","sortOrder":11,"damagePrice":1}""")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
        call(manager, "PUT", ITEMS + "/" + id, """
                {"code":"CURTAIN","name":"Rèm cửa","sortOrder":10,"damagePrice":300000,"active":false}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.damagePrice").value(300000));
        call(staff, "POST", ITEMS, """
                {"code":"X","name":"X","sortOrder":1,"damagePrice":1}""").andExpect(status().isForbidden());
        call(manager, "POST", ITEMS, """
                {"code":"Y","name":"Y","sortOrder":1,"damagePrice":-1}""").andExpect(status().isBadRequest());
        call(manager, "DELETE", ITEMS + "/" + id, null).andExpect(status().isNoContent());
    }

    @Test
    void deleteUsedItem_409InUse_andPriceEditKeepsOldRecord() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long b = booking(s, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        jdbc.sql("""
                INSERT INTO inspection_records (booking_id, kind, items, created_at)
                VALUES (?, 'CHECK_IN', '[{"code":"FAN","name":"Quạt","condition":"OK","damagePrice":400000}]', now())""")
                .param(b).update();
        long fan = jdbc.sql("SELECT id FROM inspection_items WHERE code = 'FAN'").query(Long.class).single();

        call(manager, "DELETE", ITEMS + "/" + fan, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
        call(manager, "PUT", ITEMS + "/" + fan, """
                {"code":"FAN","name":"Quạt","sortOrder":6,"damagePrice":900000,"active":true}""").andExpect(status().isOk());

        String stored = jdbc.sql("SELECT items->0->>'damagePrice' FROM inspection_records WHERE booking_id = ?").param(b)
                .query(String.class).single();
        assertThat(stored).isEqualTo("400000");
    }
}
