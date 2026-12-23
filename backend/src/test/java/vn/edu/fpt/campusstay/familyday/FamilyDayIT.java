package vn.edu.fpt.campusstay.familyday;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.PushClient.Result;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The manager's side (spec 2026-12-23 ngay-gia-dinh 5.1, 5.5). */
class FamilyDayIT extends FamilyDayTestBase {

    @Test
    void publishing_reachesThePhonesOfItsBuildingsOnly() throws Exception {
        long here = living("SE180001", roomA);
        long there = living("SE180002", roomB);
        call(token(here), "PUT", "/me/devices", "{\"token\":\"here:1\"}").andExpect(status().isNoContent());
        call(token(there), "PUT", "/me/devices", "{\"token\":\"there:1\"}").andExpect(status().isNoContent());
        when(pushClient.enabled()).thenReturn(true);
        when(pushClient.send(anyString(), anyString(), anyString())).thenReturn(Result.SENT);
        published();
        verify(pushClient, timeout(3000)).send(eq("here:1"), eq("Ngày gia đình"), anyString()); // sent on its own thread
        verify(pushClient, after(300).times(1)).send(anyString(), anyString(), anyString());
    }

    @Test
    void aBuildingOfADay_isNotDeleted() throws Exception {
        long empty = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_C', 'Tòa C') RETURNING id").query(Long.class).single();
        publish(day(SLOTS, "2026-12-11T10:00:00Z").replace("[" + buildingA + "]", "[" + empty + "]")).andExpect(status().isCreated());
        call(manager, "DELETE", "/admin/buildings/" + empty, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Tòa nhà có trong ngày gia đình nên không xóa được; hãy chuyển sang vô hiệu hóa"));
    }

    @Test
    void managerPublishes_slotsInOrder() throws Exception {
        publish(day(SLOTS, "2026-12-11T10:00:00Z")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Ngày gia đình"))
                .andExpect(jsonPath("$.note").doesNotExist())
                .andExpect(jsonPath("$.heldOn").value("2026-12-12"))
                .andExpect(jsonPath("$.buildingCodes", contains("DOM_A")))
                .andExpect(jsonPath("$.status").value("UPCOMING"))
                .andExpect(jsonPath("$.canCancel").value(true))
                .andExpect(jsonPath("$.createdBy").isNotEmpty())
                .andExpect(jsonPath("$.slots", hasSize(2)))
                .andExpect(jsonPath("$.slots[0].startsAt").value(NINE.toString()))
                .andExpect(jsonPath("$.slots[0].endsAt").value(ELEVEN.toString()))
                .andExpect(jsonPath("$.slots[0].capacity").value(3))
                .andExpect(jsonPath("$.slots[0].registered").value(0));
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'FAMILY_DAY_CREATE'")).isEqualTo(1);
    }

    @Test
    void badSlotsAndDeadlines_areRefused() throws Exception {
        String close = "2026-12-11T10:00:00Z";
        for (String slots : new String[]{
                "[{\"startsAt\":\"11:00\",\"endsAt\":\"09:00\",\"capacity\":3}]",
                "[{\"startsAt\":\"09:00\",\"endsAt\":\"11:00\",\"capacity\":3},{\"startsAt\":\"10:59\",\"endsAt\":\"12:00\",\"capacity\":3}]"}) {
            publish(day(slots, close)).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("SLOTS_INVALID"));
        }
        for (String closes : new String[]{NOW.toString(), "2026-12-12T02:00:01Z"}) {
            publish(day(SLOTS, closes)).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("REGISTRATION_CLOSES_INVALID"));
        }
        publish(day("[]", close)).andExpect(status().isBadRequest());
        publish(day(SLOTS, close).replace("[" + buildingA + "]", "[]")).andExpect(status().isBadRequest());
        publish(day(SLOTS, close).replace("[" + buildingA + "]", "[99999]")).andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM family_days")).isZero();
        // Touching slots, and a deadline exactly when the first one starts, are fine.
        publish(day("[{\"startsAt\":\"09:00\",\"endsAt\":\"11:00\",\"capacity\":3},{\"startsAt\":\"11:00\",\"endsAt\":\"12:00\",\"capacity\":3}]",
                NINE.toString())).andExpect(status().isCreated());
    }

    @Test
    void onlyTheManagerPublishes_staffRead_othersNothing() throws Exception {
        long id = published();
        call(staff, "POST", ADMIN, day(SLOTS, "2026-12-11T10:00:00Z")).andExpect(status().isForbidden());
        call(staff, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Trời mưa bão lớn\"}").andExpect(status().isForbidden());
        call(staff, "GET", ADMIN, null).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        call(staff, "GET", ADMIN + "/" + id, null).andExpect(status().isOk());
        for (String path : new String[]{ADMIN, ADMIN + "/" + id, ADMIN + "/" + id + "/guests"}) {
            call(bearer(Role.SUPER_ADMIN), "GET", path, null).andExpect(status().isForbidden());
        }
        call(token(living("SE180001", roomA)), "GET", ADMIN, null).andExpect(status().isForbidden());
        call(manager, "GET", ADMIN + "/99999", null).andExpect(status().isNotFound());
    }

    @Test
    void cancelling_tellsTheRegistered_andStopsEverything() throws Exception {
        long id = published();
        long a = living("SE180001", roomA);
        long quiet = living("SE180002", roomA);
        register(a, id, slot(id, 0), guest("Trần Thị Hoa", 1975)).andExpect(status().isCreated());

        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"  ngắn   \"}").andExpect(status().isBadRequest());
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Trời mưa bão lớn\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.cancelReason").value("Trời mưa bão lớn"))
                .andExpect(jsonPath("$.canCancel").value(false));

        assertThat(jdbc.sql("SELECT body FROM notifications WHERE student_id = ?").param(a).query(String.class).single())
                .contains("Trời mưa bão lớn", "12/12/2026").doesNotContain("Hoa");
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ?", quiet)).isZero();
        register(quiet, id, slot(id, 0), guest("Bố", 1970)).andExpect(status().isNotFound());
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Trời mưa bão lớn\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAMILY_DAY_CANCELLED"));
        clock.set(NINE);
        desk(guestIds(a).getFirst(), "check-in").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FAMILY_DAY_CANCELLED"));
    }

    @Test
    void cannotCancelOnceAGuestCameIn_orWhenOver() throws Exception {
        long id = published();
        long a = living("SE180001", roomA);
        register(a, id, slot(id, 0), guest("Mẹ", 1975));
        clock.set(NINE);
        desk(guestIds(a).getFirst(), "check-in").andExpect(status().isOk());
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Trời mưa bão lớn\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAMILY_DAY_STARTED"));

        desk(guestIds(a).getFirst(), "undo-check-in").andExpect(status().isOk());
        clock.set(ELEVEN.plus(Duration.ofHours(5)));
        call(manager, "POST", ADMIN + "/" + id + "/cancel", "{\"reason\":\"Trời mưa bão lớn\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAMILY_DAY_ENDED"));
        call(manager, "GET", ADMIN + "/" + id, null).andExpect(jsonPath("$.status").value("ENDED"));
    }

    @Test
    void figuresPerSlot() throws Exception {
        long id = published();
        long a = living("SE180001", roomA);
        long b = living("SE180002", roomA);
        register(a, id, slot(id, 0), guest("Mẹ", 1975), guest("Bố", 1970));
        register(b, id, slot(id, 0), guest("Cô", 1980));
        clock.set(NINE);
        desk(guestIds(a).get(0), "check-in");
        desk(guestIds(a).get(1), "check-in");
        desk(guestIds(a).get(1), "check-out");
        clock.set(ELEVEN);
        call(manager, "GET", ADMIN + "/" + id, null)
                .andExpect(jsonPath("$.slots[0].registered").value(3)).andExpect(jsonPath("$.slots[0].arrived").value(2))
                .andExpect(jsonPath("$.slots[0].inside").value(1)).andExpect(jsonPath("$.slots[0].overdue").value(1))
                .andExpect(jsonPath("$.slots[0].noShow").value(1)).andExpect(jsonPath("$.slots[1].registered").value(0));
    }
}
