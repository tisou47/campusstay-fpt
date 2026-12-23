package vn.edu.fpt.campusstay.maintenance;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A repair ticket about a thing in the room's register (spec 2026-12-22-tai-san-phong §4.2 rule 8). */
class MaintenanceAssetIT extends MaintenanceTestBase {

    static final String NOTHING_WRONG = "{\"reason\":\"Bàn vẫn chắc\"}";

    @Autowired MaintenanceService service;

    long a;
    long desk;

    @BeforeEach
    void inBedOne() {
        a = livingStudent("SE160001", room101);
        desk = asset(room101, "B1", "DESK");
    }

    static String about(long asset) {
        return body("FURNITURE", "NORMAL", List.of()).replace("\"photoIds\"", "\"assetId\":" + asset + ",\"photoIds\"");
    }

    ResultActions report(long asset) throws Exception {
        return call(token(a), "POST", ME, about(asset));
    }

    String condition(long asset) {
        return jdbc.sql("SELECT condition FROM room_assets WHERE id = ?").param(asset).query(String.class).single();
    }

    void set(long asset, String condition) {
        jdbc.sql("UPDATE room_assets SET condition = ? WHERE id = ?").params(condition, asset).update();
    }

    /** Taken and marked fixed by the manager. */
    void resolve(long id) throws Exception {
        call(manager, "POST", ADMIN + "/" + id + "/take", null).andExpect(status().isOk());
        call(manager, "POST", ADMIN + "/" + id + "/resolve", "{\"note\":\"Đã thay mặt bàn\"}").andExpect(status().isOk());
    }

    @Test
    void reportNamesAnAsset() throws Exception {
        long id = ((Number) read(report(desk).andExpect(status().isCreated())
                .andExpect(jsonPath("$.request.assetId").value(desk)).andExpect(jsonPath("$.request.assetName").value("Bàn học"))
                .andExpect(jsonPath("$.request.assetCode").value("TS-%06d".formatted(desk))), "$.request.id")).longValue();
        assertThat(condition(desk)).isEqualTo("OK");
        call(staff, "GET", "/admin/rooms/" + room101 + "/assets", null)
                .andExpect(jsonPath("$[?(@.id == " + desk + ")].openRequestId").value((int) id))
                .andExpect(jsonPath("$[?(@.id == " + desk + ")].openRequestCode").value("SC-%06d".formatted(id)));
        report(asset(room101, null, "AIR_CON")).andExpect(status().isCreated());
    }

    @Test
    void notYours() throws Exception {
        long door = asset(room101, null, "DOOR");
        jdbc.sql("UPDATE room_assets SET removed_at = now() WHERE id = ?").param(door).update();
        for (long other : new long[] {asset(room101, "B2", "DESK"), asset(room102, null, "AIR_CON"), door, 999_999}) {
            report(other).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("ASSET_NOT_YOURS"));
        }
        assertThat(count("SELECT count(*) FROM maintenance_requests")).isZero();
    }

    @Test
    void oldAppSendsNoAsset() throws Exception {
        call(token(a), "POST", ME, body("FURNITURE", "NORMAL", List.of())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.request.assetId").isEmpty()).andExpect(jsonPath("$.request.assetCode").isEmpty());
        resolve(count("SELECT max(id) FROM maintenance_requests"));
        assertThat(count("SELECT count(*) FROM room_asset_events")).isZero();
    }

    @Test
    void resolvedMakesItGood_reopenedMakesItDamaged() throws Exception {
        set(desk, "MISSING");
        long id = newRequest(a, about(desk));
        resolve(id);
        assertThat(condition(desk)).isEqualTo("OK");
        call(token(a), "POST", ME + "/" + id + "/reopen", "{\"reason\":\"Bàn vẫn lung lay\"}").andExpect(status().isOk());
        assertThat(condition(desk)).isEqualTo("DAMAGED");
        assertThat(jdbc.sql("""
                        SELECT string_agg(from_condition || '>' || to_condition || ':' || source || ':' || source_id, ' ' ORDER BY id)
                        FROM room_asset_events WHERE asset_id = ?""").param(desk).query(String.class).single())
                .isEqualTo("MISSING>OK:MAINTENANCE:%d OK>DAMAGED:MAINTENANCE:%d".formatted(id, id));
    }

    @Test
    void cancelAndAutoCloseChangeNothing() throws Exception {
        set(desk, "DAMAGED");
        long id = newRequest(a, about(desk));
        call(token(a), "POST", ME + "/" + id + "/cancel", null).andExpect(status().isOk());
        assertThat(condition(desk)).isEqualTo("DAMAGED");
        id = newRequest(a, about(desk));
        resolve(id);
        set(desk, "DAMAGED"); // broken again before anyone confirmed
        assertThat(service.autoClose(NOW.plus(Duration.ofDays(30)))).isEqualTo(1);
        assertThat(condition(desk)).isEqualTo("DAMAGED");
    }

    @Test
    void confirmedDamageReachesTheRegister() throws Exception {
        long id = newRequest(a, about(desk));
        call(manager, "POST", ADMIN + "/" + id + "/confirm-damage", null).andExpect(status().isConflict()); // not taken yet
        call(staff, "POST", ADMIN + "/" + id + "/take", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.actions", hasItems("CONFIRM_DAMAGE", "NOT_DAMAGED")));
        assertThat(condition(desk)).isEqualTo("OK");
        call(staff, "POST", ADMIN + "/" + id + "/confirm-damage", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.events[-1].kind").value("DAMAGE_CONFIRMED"))
                .andExpect(jsonPath("$.actions", not(hasItem("CONFIRM_DAMAGE")))).andExpect(jsonPath("$.actions", not(hasItem("NOT_DAMAGED"))));
        assertThat(condition(desk)).isEqualTo("DAMAGED");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'MAINTENANCE_DAMAGE_CONFIRMED'")).isEqualTo(1);
        call(staff, "POST", ADMIN + "/" + id + "/confirm-damage", null).andExpect(status().isConflict());
        call(staff, "POST", ADMIN + "/" + id + "/not-damaged", NOTHING_WRONG).andExpect(status().isConflict());
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Không sửa được\"}").andExpect(status().isOk());
        assertThat(condition(desk)).isEqualTo("DAMAGED");
    }

    @Test
    void notDamagedCancelsWithTheReason_registerUnchanged() throws Exception {
        long id = newRequest(a, about(desk));
        call(staff, "POST", ADMIN + "/" + id + "/not-damaged", NOTHING_WRONG).andExpect(status().isForbidden()); // nobody holds it
        call(staff, "POST", ADMIN + "/" + id + "/take", null).andExpect(status().isOk());
        call(staff, "POST", ADMIN + "/" + id + "/not-damaged", "{\"reason\":\" \"}").andExpect(status().isBadRequest());
        call(staff, "POST", ADMIN + "/" + id + "/not-damaged", NOTHING_WRONG).andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("CANCELLED"))
                .andExpect(jsonPath("$.events[-1].kind").value("NOT_DAMAGED")).andExpect(jsonPath("$.events[-1].note").value("Bàn vẫn chắc"));
        assertThat(condition(desk)).isEqualTo("OK");
        assertThat(jdbc.sql("SELECT cancel_reason FROM maintenance_requests WHERE id = ?").param(id).query(String.class).single())
                .isEqualTo("Bàn vẫn chắc");
        call(token(a), "GET", ME + "/" + id, null).andExpect(jsonPath("$.events[-1].kind").value("NOT_DAMAGED"));
    }

    @Test
    void damageAnswers_missingThingAndNoThing() throws Exception {
        set(desk, "MISSING");
        long missing = newRequest(a, about(desk));
        call(staff, "POST", ADMIN + "/" + missing + "/take", null)
                .andExpect(jsonPath("$.actions", not(hasItem("CONFIRM_DAMAGE")))).andExpect(jsonPath("$.actions", not(hasItem("NOT_DAMAGED"))));
        call(staff, "POST", ADMIN + "/" + missing + "/confirm-damage", null).andExpect(status().isConflict());
        assertThat(condition(desk)).isEqualTo("MISSING");
        long bare = newRequest(a, body("OTHER", "NORMAL", List.of()));
        call(staff, "POST", ADMIN + "/" + bare + "/take", null)
                .andExpect(jsonPath("$.actions", not(hasItem("CONFIRM_DAMAGE")))).andExpect(jsonPath("$.actions", hasItem("NOT_DAMAGED")));
        call(staff, "POST", ADMIN + "/" + bare + "/confirm-damage", null).andExpect(status().isConflict());
        call(staff, "POST", ADMIN + "/" + bare + "/not-damaged", NOTHING_WRONG).andExpect(status().isOk());
    }

    @Test
    void onlyTheHolderOrAManagerAnswers() throws Exception {
        long id = newRequest(a, about(desk));
        call(manager, "POST", ADMIN + "/" + id + "/take", null).andExpect(status().isOk());
        call(staff, "GET", ADMIN + "/" + id, null)
                .andExpect(jsonPath("$.actions", not(hasItem("CONFIRM_DAMAGE")))).andExpect(jsonPath("$.actions", not(hasItem("NOT_DAMAGED"))));
        call(staff, "POST", ADMIN + "/" + id + "/confirm-damage", null).andExpect(status().isForbidden());
        call(staff, "POST", ADMIN + "/" + id + "/not-damaged", NOTHING_WRONG).andExpect(status().isForbidden());
        call(token(a), "POST", ADMIN + "/" + id + "/confirm-damage", null).andExpect(status().isForbidden());
        assertThat(condition(desk)).isEqualTo("OK");
    }

    @Test
    void assetRemovedMeanwhile() throws Exception {
        set(desk, "DAMAGED");
        long id = newRequest(a, about(desk));
        jdbc.sql("UPDATE room_assets SET removed_at = now() WHERE id = ?").param(desk).update();
        resolve(id);
        assertThat(condition(desk)).isEqualTo("DAMAGED");
        call(token(a), "GET", ME + "/" + id, null).andExpect(jsonPath("$.request.assetName").value("Bàn học"));
    }

    @Test
    void myAssets() throws Exception {
        set(desk, "DAMAGED");
        int shared = (int) count("SELECT count(*) FROM inspection_items WHERE scope = 'SHARED'");
        call(token(a), "GET", "/me/assets", null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(4 + shared)))
                .andExpect(jsonPath("$[1].id").value(desk)).andExpect(jsonPath("$[1].name").value("Bàn học"))
                .andExpect(jsonPath("$[1].code").value("TS-%06d".formatted(desk))).andExpect(jsonPath("$[1].scope").value("PERSONAL"))
                .andExpect(jsonPath("$[1].condition").value("DAMAGED"))
                .andExpect(jsonPath("$[1].requestCategory").value("FURNITURE"))
                .andExpect(jsonPath("$[?(@.name == 'Rèm')].requestCategory").value("FURNITURE"))
                .andExpect(jsonPath("$[?(@.name == 'Đèn trần')].requestCategory").value("ELECTRICAL"))
                .andExpect(jsonPath("$[?(@.name == 'Vòi nước')].requestCategory").value("PLUMBING"));
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT'").update();
        call(token(a), "GET", "/me/assets", null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        call(staff, "GET", "/me/assets", null).andExpect(status().isForbidden());
    }
}
