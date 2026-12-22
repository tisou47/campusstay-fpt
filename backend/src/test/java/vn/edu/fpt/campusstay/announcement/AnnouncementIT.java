package vn.edu.fpt.campusstay.announcement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Bảng tin (spec 2026-12-22 bang-tin): who posts, who sees what and until when. */
class AnnouncementIT extends OperationsTestBase {
    private static final String ADMIN = "/admin/announcements";
    private static final String ME = "/me/announcements";

    private long buildingB;
    private long roomA;
    private long roomB;

    @BeforeEach
    void buildings() {
        buildingB = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_B', 'Tòa B') RETURNING id").query(Long.class).single();
        roomA = room(r4, "101", Gender.MALE);
        roomB = room(r4, "102", Gender.MALE);
        jdbc.sql("UPDATE rooms SET building_id = ? WHERE id = ?").params(buildingB, roomB).update();
    }

    private static String post(String audience, String buildingIds, String title, String more) {
        return "{\"category\":\"OPERATIONS\",\"audience\":\"" + audience + "\",\"buildingIds\":" + buildingIds + ",\"title\":\"" + title
                + "\",\"body\":\"Nội dung\"" + more + "}";
    }

    private long posted(String audience, String buildingIds, String title, String more) throws Exception {
        return id(call(manager, "POST", ADMIN, post(audience, buildingIds, title, more)).andExpect(status().isCreated()));
    }

    private long toAll(String title) throws Exception {
        return posted("ALL", "null", title, "");
    }

    private List<String> seenBy(long student) throws Exception {
        return read(call(token(student), "GET", ME, null).andExpect(status().isOk()), "$[*].title");
    }

    private ResultActions act(long id, String action) throws Exception {
        return call(manager, "POST", ADMIN + "/" + id + "/" + action, null);
    }

    private long audits(String action) {
        return count("SELECT count(*) FROM audit_log WHERE action = ?", action);
    }

    @Test
    void managerPosts() throws Exception {
        call(manager, "POST", ADMIN, """
                {"category":"RULES","audience":"BUILDINGS","buildingIds":[%d,%d],"title":"  Giờ đóng cổng ","body":" Dòng 1\\nDòng 2 ",
                 "pinned":true,"expiresOn":"2026-12-20"}""".formatted(buildingB, buildingB))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Giờ đóng cổng"))
                .andExpect(jsonPath("$.body").value("Dòng 1\nDòng 2"))
                .andExpect(jsonPath("$.buildingCodes.length()").value(1))
                .andExpect(jsonPath("$.buildingCodes[0]").value("DOM_B"))
                .andExpect(jsonPath("$.pinned").value(true))
                .andExpect(jsonPath("$.expiresOn").value("2026-12-20"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.createdBy").isNotEmpty())
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.readCount").value(0));
        assertThat(audits("ANNOUNCEMENT_CREATE")).isEqualTo(1);
    }

    @Test
    void audienceDecidesWhoSees() throws Exception {
        long living = student("SE180001", Gender.MALE);
        booking(living, bed(roomA, "B1"), fall, "CHECKED_IN");
        long overstaying = student("SE180002", Gender.MALE);
        booking(overstaying, bed(roomA, "B2"), fall, "OVERSTAY");
        long elsewhere = student("SE180003", Gender.MALE);
        booking(elsewhere, bed(roomB, "B1"), fall, "CHECKED_IN");
        long homeless = student("SE180004", Gender.MALE);
        long leaving = student("SE180005", Gender.MALE);
        booking(leaving, bed(roomA, "B3"), fall, "CHECKOUT_PENDING");
        toAll("all");
        posted("RESIDENTS", "null", "residents", "");
        posted("BUILDINGS", "[" + buildingA + "]", "A", "");

        assertThat(seenBy(living)).containsExactly("A", "residents", "all");
        assertThat(seenBy(overstaying)).containsExactly("A", "residents", "all");
        assertThat(seenBy(elsewhere)).containsExactly("residents", "all");
        assertThat(seenBy(homeless)).containsExactly("all");
        assertThat(seenBy(leaving)).containsExactly("all");
    }

    @Test
    void audienceIsDecidedWhenReading() throws Exception {
        long s = student("SE180001", Gender.MALE);
        posted("BUILDINGS", "[" + buildingA + "]", "A", "");
        assertThat(seenBy(s)).isEmpty();
        long stay = booking(s, bed(roomA, "B1"), fall, "CHECKED_IN");
        assertThat(seenBy(s)).containsExactly("A");
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT' WHERE id = ?").param(stay).update();
        assertThat(seenBy(s)).isEmpty();
    }

    @Test
    void oneStudentManyStaysSeesItOnce() throws Exception {
        long s = student("SE180001", Gender.MALE);
        booking(s, bed(roomA, "B2"), fall, "TRANSFERRED");
        booking(s, bed(roomA, "B1"), fall, "CHECKED_IN");
        booking(s, bed(roomA, "B1"), spring, "ASSIGNED");
        posted("BUILDINGS", "[" + buildingA + "," + buildingB + "]", "A", "");
        assertThat(seenBy(s)).containsExactly("A");
    }

    @Test
    void showsUntilTheEndOfItsLastDay() throws Exception {
        long s = student("SE180001", Gender.MALE);
        posted("ALL", "null", "today", ",\"expiresOn\":\"2026-12-09\"");
        String token = token(s);
        clock.set(Instant.parse("2026-12-09T16:59:00Z"));
        call(token, "GET", ME, null).andExpect(jsonPath("$.length()").value(1));
        clock.set(Instant.parse("2026-12-09T17:00:00Z"));
        call(token, "GET", ME, null).andExpect(jsonPath("$.length()").value(0));
        call(manager, "GET", ADMIN, null).andExpect(jsonPath("$.items[0].status").value("EXPIRED"));
    }

    @Test
    void pinnedFirstThenNewest() throws Exception {
        long s = student("SE180001", Gender.MALE);
        toAll("old");
        posted("ALL", "null", "pinned", ",\"pinned\":true");
        toAll("new");
        assertThat(seenBy(s)).containsExactly("pinned", "new", "old");
        List<String> all = read(call(manager, "GET", ADMIN, null), "$.items[*].title");
        assertThat(all).containsExactly("pinned", "new", "old");

        jdbc.sql("""
                INSERT INTO announcements (category, audience, title, body, created_by, created_at)
                SELECT category, audience, 'x', body, created_by, created_at FROM announcements, generate_series(1, 20)""").update();
        assertThat(seenBy(s)).hasSize(50).startsWith("pinned");
    }


    @Test
    void pinUnpinRemove() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long a = toAll("a");
        act(a, "pin").andExpect(status().isOk()).andExpect(jsonPath("$.pinned").value(true));
        act(a, "pin").andExpect(status().isOk());
        assertThat(audits("ANNOUNCEMENT_PIN")).isEqualTo(1);
        act(a, "unpin").andExpect(jsonPath("$.pinned").value(false));
        assertThat(audits("ANNOUNCEMENT_UNPIN")).isEqualTo(1);
        act(a, "remove").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REMOVED"))
                .andExpect(jsonPath("$.removedAt").value(NOW.toString()));
        assertThat(audits("ANNOUNCEMENT_REMOVE")).isEqualTo(1);
        assertThat(seenBy(s)).isEmpty();

        long expired = posted("ALL", "null", "b", ",\"expiresOn\":\"2026-12-09\"");
        jdbc.sql("UPDATE announcements SET expires_on = '2026-12-08' WHERE id = ?").param(expired).update();
        for (long closed : List.of(a, expired)) {
            for (String action : List.of("pin", "unpin", "remove")) {
                act(closed, action).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ANNOUNCEMENT_CLOSED"));
            }
        }
        act(9999, "remove").andExpect(status().isNotFound());
    }

    @Test
    void readingTwiceCountsOnce() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long a = toAll("a");
        call(token(s), "GET", ME, null).andExpect(jsonPath("$[0].read").value(false));
        call(token(s), "POST", ME + "/" + a + "/read", null).andExpect(status().isNoContent());
        call(token(s), "POST", ME + "/" + a + "/read", null).andExpect(status().isNoContent());
        call(token(s), "GET", ME, null).andExpect(jsonPath("$[0].read").value(true));
        call(token(student("SE180002", Gender.MALE)), "GET", ME, null).andExpect(jsonPath("$[0].read").value(false));
        call(manager, "GET", ADMIN, null).andExpect(jsonPath("$.items[0].readCount").value(1));
    }

    @Test
    void cannotReadWhatIsNotShown() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long other = posted("BUILDINGS", "[" + buildingA + "]", "A", "");
        long removed = toAll("gone");
        act(removed, "remove");
        for (long id : List.of(other, removed, 9999L)) {
            call(token(s), "POST", ME + "/" + id + "/read", null).andExpect(status().isNotFound());
        }
        assertThat(count("SELECT count(*) FROM announcement_reads")).isZero();
    }

    @Test
    void rejectsBadInput() throws Exception {
        String ok = post("ALL", "null", "t", "");
        for (String bad : List.of(post("ALL", "null", " ", ""), post("ALL", "null", "x".repeat(201), ""),
                ok.replace("Nội dung", " "), ok.replace("Nội dung", "x".repeat(4001)), ok.replace("OPERATIONS", "OTHER"),
                post("EVERYONE", "null", "t", ""), post("BUILDINGS", "null", "t", ""), post("BUILDINGS", "[]", "t", ""),
                post("BUILDINGS", "[null]", "t", ""))) {
            call(manager, "POST", ADMIN, bad).andExpect(status().isBadRequest());
        }
        call(manager, "POST", ADMIN, post("BUILDINGS", "[9999]", "t", "")).andExpect(status().isNotFound());
        call(manager, "POST", ADMIN, post("ALL", "null", "t", ",\"expiresOn\":\"2026-12-08\""))
                .andExpect(status().is(HttpStatus.UNPROCESSABLE_CONTENT.value())).andExpect(jsonPath("$.code").value("EXPIRY_IN_PAST"));
        assertThat(count("SELECT count(*) FROM announcements")).isZero();

        posted("ALL", "[" + buildingA + "]", "t", "");
        assertThat(count("SELECT count(*) FROM announcement_buildings")).isZero();
    }

    @Test
    void listFiltersAndPages() throws Exception {
        toAll("a");
        long gone = toAll("gone");
        act(gone, "remove");
        toAll("b");
        call(manager, "GET", ADMIN + "?status=ACTIVE&size=1&page=1", null).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].title").value("a"));
        call(manager, "GET", ADMIN + "?status=CLOSED", null).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("gone"));
        call(manager, "GET", ADMIN, null).andExpect(jsonPath("$.total").value(3));
    }

    @Test
    void onlyTheManager() throws Exception {
        String student = token(student("SE180001", Gender.MALE));
        for (String other : List.of(staff, accountant, student)) {
            call(other, "GET", ADMIN, null).andExpect(status().isForbidden());
            call(other, "POST", ADMIN, post("ALL", "null", "t", "")).andExpect(status().isForbidden());
        }
        call(manager, "GET", ME, null).andExpect(status().isForbidden());
    }

    @Test
    void deletions() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long a = toAll("a");
        call(token(s), "POST", ME + "/" + a + "/read", null).andExpect(status().isNoContent());
        call(manager, "DELETE", "/admin/students/" + s, null).andExpect(status().isNoContent());

        long empty = jdbc.sql("INSERT INTO buildings (code, name) VALUES ('DOM_C', 'Tòa C') RETURNING id").query(Long.class).single();
        posted("BUILDINGS", "[" + empty + "]", "C", "");
        call(manager, "DELETE", "/admin/buildings/" + empty, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"))
                .andExpect(jsonPath("$.message").value("Tòa nhà có trong bảng tin nên không xóa được; hãy chuyển sang vô hiệu hóa"));
    }
}
