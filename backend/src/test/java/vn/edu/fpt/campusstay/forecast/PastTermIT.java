package vn.edu.fpt.campusstay.forecast;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.fpt.campusstay.auth.Role;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.lang.Thread.sleep;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Plan du-bao-ky-toi, Việc 1: terms from before the system, entered by hand (spec 5.1). */
class PastTermIT extends ForecastTestBase {

    private static final String PATH = "/admin/past-terms";

    @Autowired PlatformTransactionManager transactions;

    private String body(String season, int year, String rooms) {
        return """
                {"season":"%s","year":%d,"latePercent":8.3,"source":"Sổ sách phòng KTX","rooms":%s}""".formatted(season, year, rooms);
    }

    private String room(long roomTypeId, String gender, int beds, int residents, Integer renewals) {
        return """
                {"roomTypeId":%d,"gender":"%s","beds":%d,"residents":%d,"renewals":%s}""".formatted(roomTypeId, gender, beds, residents, renewals);
    }

    private String rooms(String... rooms) {
        return "[" + String.join(",", rooms) + "]";
    }

    private String summer2026() {
        return body("SUMMER", 2026, rooms(room(r4, "MALE", 8, 6, 4), room(r2, "FEMALE", 4, 3, null)));
    }

    @Test
    void create_list_update_delete_eachLogged() throws Exception {
        long id = id(call(manager, "POST", PATH, summer2026()).andExpect(status().isCreated()));
        call(manager, "POST", PATH, body("SPRING", 2026, rooms(room(r4, "MALE", 8, 5, 3)))).andExpect(status().isCreated());

        call(accountant, "GET", PATH, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].name").value("Summer2026"))
                .andExpect(jsonPath("$[0].season").value("SUMMER"))
                .andExpect(jsonPath("$[0].year").value(2026))
                .andExpect(jsonPath("$[0].latePercent").value(8.3))
                .andExpect(jsonPath("$[0].source").value("Sổ sách phòng KTX"))
                .andExpect(jsonPath("$[0].rooms.length()").value(2))
                .andExpect(jsonPath("$[0].rooms[0].roomTypeId").value(r4))
                .andExpect(jsonPath("$[0].rooms[0].roomTypeName").value("Phòng 4 người"))
                .andExpect(jsonPath("$[0].rooms[0].gender").value("MALE"))
                .andExpect(jsonPath("$[0].rooms[0].beds").value(8))
                .andExpect(jsonPath("$[0].rooms[0].residents").value(6))
                .andExpect(jsonPath("$[0].rooms[0].renewals").value(4))
                .andExpect(jsonPath("$[0].rooms[1].renewals").doesNotExist())
                .andExpect(jsonPath("$[1].name").value("Spring2026"));

        call(manager, "PUT", PATH + "/" + id, body("SUMMER", 2026, rooms(room(r4, "MALE", 8, 7, null))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rooms.length()").value(1))
                .andExpect(jsonPath("$.rooms[0].residents").value(7));
        call(manager, "DELETE", PATH + "/" + id, null).andExpect(status().isNoContent());
        call(manager, "DELETE", PATH + "/" + id, null).andExpect(status().isNotFound());
        call(manager, "PUT", PATH + "/" + id, summer2026()).andExpect(status().isNotFound());

        assertThat(count("SELECT count(*) FROM past_terms")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE target_type = 'PAST_TERM' AND target_id = ?", String.valueOf(id)))
                .isEqualTo(3);
        assertThat(count("""
                SELECT count(*) FROM audit_log WHERE action IN ('PAST_TERM_CREATE', 'PAST_TERM_UPDATE', 'PAST_TERM_DELETE')""")).isEqualTo(4);
    }

    @Test
    void roles_managerWrites_accountantReads_othersNot() throws Exception {
        call(accountant, "POST", PATH, summer2026()).andExpect(status().isForbidden());
        call(staff, "GET", PATH, null).andExpect(status().isForbidden());
        call(bearer(Role.SUPER_ADMIN), "GET", PATH, null).andExpect(status().isForbidden());
        long id = id(call(manager, "POST", PATH, summer2026()).andExpect(status().isCreated()));
        call(accountant, "PUT", PATH + "/" + id, summer2026()).andExpect(status().isForbidden());
        call(accountant, "DELETE", PATH + "/" + id, null).andExpect(status().isForbidden());
        call(manager, "GET", PATH, null).andExpect(status().isOk());
    }

    @Test
    void termNotOverYet_refused() throws Exception {
        // Today is 2026-12-09: Fall 2026 runs until the end of December.
        call(manager, "POST", PATH, body("FALL", 2026, rooms(room(r4, "MALE", 8, 6, 4)))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PAST_TERM_NOT_OVER"));
        call(manager, "POST", PATH, body("SPRING", 2027, rooms(room(r4, "MALE", 8, 6, 4)))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PAST_TERM_NOT_OVER"));
    }

    @Test
    void numbers_eachMistakeNamesItsCell() throws Exception {
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(r4, "MALE", 8, 3, 4))))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PAST_TERM_NUMBERS"))
                .andExpect(jsonPath("$.message", containsString("Phòng 4 người, nam")));
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(r2, "FEMALE", 4, 9, null))))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PAST_TERM_NUMBERS"))
                .andExpect(jsonPath("$.message", containsString("Phòng 2 người, nữ")));
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(r4, "MALE", 8, 3, 1), room(r4, "MALE", 4, 1, 0))))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PAST_TERM_NUMBERS"))
                .andExpect(jsonPath("$.message", containsString("Phòng 4 người, nam")));
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(r4, "MALE", 0, 0, null))))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PAST_TERM_NUMBERS"));
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(999_999, "MALE", 8, 3, 1))))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PAST_TERM_NUMBERS"));
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(r4, "MALE", 8, -1, null))))
                .andExpect(status().isBadRequest());
        call(manager, "POST", PATH, summer2026().replace("Sổ sách phòng KTX", " ")).andExpect(status().isBadRequest());
        call(manager, "POST", PATH, summer2026().replace("Sổ sách phòng KTX", "x".repeat(201))).andExpect(status().isBadRequest());
        call(manager, "POST", PATH, summer2026().replace("8.3", "100.5")).andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM past_terms")).isZero();
    }

    @Test
    void twoRoomTypesWithTheSameName_areDifferentCells() throws Exception {
        long twin = roomType("R4B", 4); // also "Phòng 4 người": names are not unique, codes are
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(r4, "MALE", 8, 6, 4), room(twin, "MALE", 4, 2, null))))
                .andExpect(status().isCreated());
    }

    @Test
    void aRoomTypeInPastFigures_cannotBeDeleted() throws Exception {
        long old = roomType("R9", 9);
        call(manager, "POST", PATH, body("SUMMER", 2026, rooms(room(old, "MALE", 9, 6, null)))).andExpect(status().isCreated());
        call(manager, "DELETE", "/admin/room-types/" + old, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"))
                .andExpect(jsonPath("$.message", containsString("số liệu kỳ cũ")));

        long snapped = roomType("R10", 10);
        jdbc.sql("INSERT INTO term_beds (term_id, room_type_id, gender, beds) VALUES (?, ?, 'MALE', 10)").params(fall, snapped).update();
        call(manager, "DELETE", "/admin/room-types/" + snapped, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));
    }

    @Test
    void sameTermTwice_orOneTheSystemHas_isAConflict() throws Exception {
        long id = id(call(manager, "POST", PATH, summer2026()).andExpect(status().isCreated()));
        call(manager, "POST", PATH, summer2026()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAST_TERM_EXISTS"));
        long spring = id(call(manager, "POST", PATH, body("SPRING", 2026, rooms(room(r4, "MALE", 8, 6, 4)))));
        call(manager, "PUT", PATH + "/" + spring, summer2026()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAST_TERM_EXISTS"));
        // Keeping its own season and year is not a conflict with itself.
        call(manager, "PUT", PATH + "/" + id, summer2026()).andExpect(status().isOk());

        term("FALL", 2025, "CLOSED", "2025-09-08", "2025-12-30");
        call(manager, "POST", PATH, body("FALL", 2025, rooms(room(r4, "MALE", 8, 6, 4)))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAST_TERM_EXISTS"));
    }

    @Test
    void twoManagersAddTheSameTerm_theSecondGets409() throws Exception {
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<Integer> second = new TransactionTemplate(transactions).execute(tx -> {
                // The first one has written its row and not committed yet: the second waits on the unique key.
                jdbc.sql("INSERT INTO past_terms (season, year, source) VALUES ('SUMMER', 2026, 'Người thứ nhất')").update();
                Future<Integer> f = pool.submit(() -> call(manager, "POST", PATH, summer2026()).andReturn().getResponse().getStatus());
                try {
                    for (int i = 0; i < 200 && jdbc.sql(
                            "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()")
                            .query(Long.class).single() == 0; i++) {
                        sleep(50);
                    }
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return f;
            });
            assertThat(second.get()).isEqualTo(409);
        }
        assertThat(count("SELECT count(*) FROM past_terms")).isEqualTo(1);
    }
}
